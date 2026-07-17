import asyncio
import json
from contextlib import asynccontextmanager
from datetime import datetime, timedelta, timezone
from pathlib import Path

import httpx
from dotenv import load_dotenv
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field
from pydantic_settings import BaseSettings, SettingsConfigDict

load_dotenv(override=False)

TELEGRAM_API_BASE = "https://api.telegram.org/bot{token}"
CHATS_FILE = Path(__file__).parent / "chats.json"
TICKET_MESSAGES_FILE = Path(__file__).parent / "ticket_messages.json"
CLEANUP_INTERVAL_SECONDS = 86400
BUTTON_UPDATE_MAX_RETRIES = 3
BUTTON_UPDATE_RETRY_BASE_DELAY = 1.0
GROUP_CHAT_TYPES = frozenset({"group", "supergroup"})
ACTIVE_MEMBER_STATUSES = frozenset({"member", "administrator", "restricted"})
INACTIVE_MEMBER_STATUSES = frozenset({"left", "kicked"})

_chats_lock = asyncio.Lock()
_registered_chats: set[int] = set()
_ticket_messages_lock = asyncio.Lock()
_ticket_messages: dict[int, dict] = {}
_polling_task: asyncio.Task | None = None
_cleanup_task: asyncio.Task | None = None


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8",
        extra="ignore")

    telegram_bot_token: str
    telegram_port: int = 5000
    telegram_proxy: str | None = None
    spring_app_url: str
    ticket_messages_ttl_days: int = Field(default=30, ge=7, le=30)

class NotifyRequest(BaseModel):
    ticketId: int
    id: int
    email: str
    title: str
    jiraUri: str
    text: str | None = None


def get_settings() -> Settings:
    return Settings()


def _load_chats_from_file() -> set[int]:
    if not CHATS_FILE.exists():
        return set()
    try:
        data = json.loads(CHATS_FILE.read_text(encoding="utf-8"))
        return {int(chat_id) for chat_id in data}
    except (json.JSONDecodeError, TypeError, ValueError):
        return set()


def _save_chats_to_file(chats: set[int]) -> None:
    CHATS_FILE.write_text(
        json.dumps(sorted(chats), indent=2),
        encoding="utf-8",
    )


async def load_chats() -> set[int]:
    async with _chats_lock:
        return set(_registered_chats)


async def add_chat(chat_id: int) -> None:
    async with _chats_lock:
        if chat_id in _registered_chats:
            return
        _registered_chats.add(chat_id)
        _save_chats_to_file(_registered_chats)


async def remove_chat(chat_id: int) -> None:
    async with _chats_lock:
        if chat_id not in _registered_chats:
            return
        _registered_chats.discard(chat_id)
        _save_chats_to_file(_registered_chats)
    await remove_chat_from_ticket_messages(chat_id)


async def init_chats() -> None:
    async with _chats_lock:
        _registered_chats.clear()
        _registered_chats.update(_load_chats_from_file())


def _utc_now() -> datetime:
    return datetime.now(timezone.utc)


def _parse_created_at(value: str | None) -> datetime:
    if not value:
        return _utc_now()
    try:
        parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        return _utc_now()
    if parsed.tzinfo is None:
        return parsed.replace(tzinfo=timezone.utc)
    return parsed.astimezone(timezone.utc)


def _normalize_ticket_entry(raw_entry: dict | int) -> dict:
    if isinstance(raw_entry, dict) and "messages" in raw_entry:
        return {
            "created_at": _parse_created_at(raw_entry.get("created_at")),
            "messages": {
                int(chat_id): int(message_id)
                for chat_id, message_id in raw_entry["messages"].items()
            },
        }

    if isinstance(raw_entry, dict):
        return {
            "created_at": _utc_now(),
            "messages": {
                int(chat_id): int(message_id)
                for chat_id, message_id in raw_entry.items()
            },
        }

    raise TypeError("invalid ticket entry")


def _load_ticket_messages_from_file() -> dict[int, dict]:
    if not TICKET_MESSAGES_FILE.exists():
        return {}
    try:
        raw = json.loads(TICKET_MESSAGES_FILE.read_text(encoding="utf-8"))
        return {
            int(ticket_id): _normalize_ticket_entry(entry)
            for ticket_id, entry in raw.items()
        }
    except (json.JSONDecodeError, TypeError, ValueError, AttributeError):
        return {}


def _save_ticket_messages_to_file(messages: dict[int, dict]) -> None:
    serializable = {
        str(ticket_id): {
            "created_at": entry["created_at"].astimezone(timezone.utc).isoformat(),
            "messages": {
                str(chat_id): message_id
                for chat_id, message_id in entry["messages"].items()
            },
        }
        for ticket_id, entry in messages.items()
    }
    TICKET_MESSAGES_FILE.write_text(
        json.dumps(serializable, indent=2),
        encoding="utf-8",
    )


async def init_ticket_messages() -> None:
    async with _ticket_messages_lock:
        _ticket_messages.clear()
        _ticket_messages.update(_load_ticket_messages_from_file())


async def save_ticket_message(ticket_id: int, chat_id: int, message_id: int) -> None:
    async with _ticket_messages_lock:
        entry = _ticket_messages.setdefault(
            ticket_id,
            {"created_at": _utc_now(), "messages": {}},
        )
        entry["messages"][chat_id] = message_id
        _save_ticket_messages_to_file(_ticket_messages)


async def get_ticket_messages(ticket_id: int) -> dict[int, int]:
    async with _ticket_messages_lock:
        entry = _ticket_messages.get(ticket_id)
        if not entry:
            return {}
        return dict(entry["messages"])


async def remove_ticket_message(ticket_id: int, chat_id: int) -> None:
    async with _ticket_messages_lock:
        entry = _ticket_messages.get(ticket_id)
        if not entry or chat_id not in entry["messages"]:
            return
        del entry["messages"][chat_id]
        if not entry["messages"]:
            del _ticket_messages[ticket_id]
        _save_ticket_messages_to_file(_ticket_messages)


async def remove_chat_from_ticket_messages(chat_id: int) -> None:
    async with _ticket_messages_lock:
        changed = False
        for ticket_id in list(_ticket_messages):
            entry = _ticket_messages[ticket_id]
            if chat_id in entry["messages"]:
                del entry["messages"][chat_id]
                changed = True
                if not entry["messages"]:
                    del _ticket_messages[ticket_id]
        if changed:
            _save_ticket_messages_to_file(_ticket_messages)


async def cleanup_expired_ticket_messages(ttl_days: int) -> int:
    cutoff = _utc_now() - timedelta(days=ttl_days)
    removed = 0
    async with _ticket_messages_lock:
        for ticket_id in list(_ticket_messages):
            created_at = _ticket_messages[ticket_id]["created_at"]
            if created_at < cutoff:
                del _ticket_messages[ticket_id]
                removed += 1
        if removed:
            _save_ticket_messages_to_file(_ticket_messages)
    return removed


async def run_ticket_messages_cleanup_loop(settings: Settings) -> None:
    while True:
        try:
            removed = await cleanup_expired_ticket_messages(settings.ticket_messages_ttl_days)
            if removed:
                print(
                    f"TTL cleanup: удалено {removed} тикет(ов) "
                    f"(старше {settings.ticket_messages_ttl_days} дн.)"
                )
        except asyncio.CancelledError:
            raise
        except Exception as e:
            print(f"Ошибка TTL cleanup: {e}")
        await asyncio.sleep(CLEANUP_INTERVAL_SECONDS)


def format_message(payload: NotifyRequest) -> str:
    if payload.text:
        return payload.text
    return (
        f"Новое обращение #{payload.id}\n"
        f"Тема: {payload.title}\n"
        f"От: {payload.email}\n"
        f"Jira: {payload.jiraUri}"
    )


def _take_in_work_keyboard(ticket_id: int) -> dict:
    return {
        "inline_keyboard": [[
            {"text": "Взято в работу", "callback_data": f"take:{ticket_id}"}
        ]]
    }


def _done_keyboard(ticket_id: int) -> dict:
    return {
        "inline_keyboard": [[
            {"text": "✅ Отправлено", "callback_data": f"done:{ticket_id}"}
        ]]
    }


def _is_group_chat(chat: dict) -> bool:
    return chat.get("type") in GROUP_CHAT_TYPES


def _is_retryable_telegram_error(detail: str) -> bool:
    detail = detail.lower()
    if "request failed" in detail:
        return True
    if any(marker in detail for marker in (
        "http 429",
        "http 502",
        "http 503",
        "http 504",
        "too many requests",
    )):
        return True
    return False


async def _telegram_api_with_retry(
    client: httpx.AsyncClient,
    token: str,
    method: str,
    *,
    params: dict | None = None,
    json_body: dict | None = None,
    max_retries: int = BUTTON_UPDATE_MAX_RETRIES,
    base_delay: float = BUTTON_UPDATE_RETRY_BASE_DELAY,
) -> dict:
    last_error: HTTPException | None = None
    for attempt in range(max_retries):
        try:
            return await _telegram_api(
                client, token, method, params=params, json_body=json_body
            )
        except HTTPException as e:
            if not _is_retryable_telegram_error(str(e.detail)):
                raise
            last_error = e
            if attempt < max_retries - 1:
                delay = base_delay * (2 ** attempt)
                print(
                    f"Telegram API retry {attempt + 1}/{max_retries - 1} "
                    f"для {method} через {delay:.1f}с: {e.detail}"
                )
                await asyncio.sleep(delay)
    assert last_error is not None
    raise last_error


async def _telegram_api(
    client: httpx.AsyncClient,
    token: str,
    method: str,
    *,
    params: dict | None = None,
    json_body: dict | None = None,
) -> dict:
    url = f"{TELEGRAM_API_BASE.format(token=token)}/{method}"
    try:
        if json_body is not None:
            response = await client.post(url, json=json_body)
        else:
            response = await client.get(url, params=params or {})
    except httpx.RequestError as e:
        raise HTTPException(
            status_code=502,
            detail=f"Telegram API request failed: {e}",
        ) from e

    if response.status_code != 200:
        raise HTTPException(
            status_code=502,
            detail=f"Telegram API error: HTTP {response.status_code}",
        )

    data = response.json()
    if not data.get("ok"):
        raise HTTPException(
            status_code=502,
            detail=f"Telegram API error: {data.get('description', 'unknown error')}",
        )
    return data


async def send_telegram_message_to_chat(
    client: httpx.AsyncClient,
    token: str,
    chat_id: int,
    text: str,
    ticket_id: int | None = None,
) -> tuple[bool, str | None, int | None]:
    url = f"{TELEGRAM_API_BASE.format(token=token)}/sendMessage"
    body: dict = {"chat_id": chat_id, "text": text}
    if ticket_id is not None:
        body["reply_markup"] = _take_in_work_keyboard(ticket_id)
    try:
        response = await client.post(url, json=body)
    except httpx.RequestError:
        return False, "request_failed", None

    try:
        data = response.json()
    except ValueError:
        return False, "invalid_response", None

    if data.get("ok"):
        message_id = data.get("result", {}).get("message_id")
        return True, None, message_id

    description = data.get("description", "unknown error")
    error_code = data.get("error_code")
    if error_code in (400, 403):
        return False, description, None
    return False, description, None


async def _update_all_ticket_buttons(
    ticket_id: int,
    text: str,
    settings: Settings,
    *,
    extra_messages: dict[int, int] | None = None,
) -> None:
    messages = await get_ticket_messages(ticket_id)
    if extra_messages:
        messages.update(extra_messages)

    if not messages:
        return

    async with httpx.AsyncClient(timeout=10.0, proxy=settings.telegram_proxy) as client:
        for chat_id, message_id in messages.items():
            try:
                await _telegram_api_with_retry(
                    client,
                    settings.telegram_bot_token,
                    "editMessageText",
                    json_body={
                        "chat_id": chat_id,
                        "message_id": message_id,
                        "text": text,
                        "reply_markup": _done_keyboard(ticket_id),
                    },
                )
            except HTTPException as e:
                detail = str(e.detail).lower()
                if "message is not modified" in detail:
                    continue
                if any(marker in detail for marker in (
                    "message to edit not found",
                    "message can't be edited",
                )):
                    await remove_ticket_message(ticket_id, chat_id)
                    continue
                if any(marker in detail for marker in (
                    "chat not found",
                    "bot was kicked",
                    "bot is not a member",
                )):
                    await remove_ticket_message(ticket_id, chat_id)
                    await remove_chat(chat_id)
                else:
                    print(f"Ошибка обновления кнопки в чате {chat_id}: {e}")


async def broadcast_message(payload: NotifyRequest, settings: Settings) -> int:
    text = format_message(payload)
    chat_ids = await load_chats()
    if not chat_ids:
        raise HTTPException(
            status_code=503,
            detail="Бот не добавлен ни в один чат",
        )

    sent_count = 0
    async with httpx.AsyncClient(timeout=10.0, proxy=settings.telegram_proxy) as client:
        for chat_id in chat_ids:
            success, error, message_id = await send_telegram_message_to_chat(
                client, settings.telegram_bot_token, chat_id, text, payload.ticketId
            )
            if success:
                sent_count += 1
                if message_id is not None:
                    await save_ticket_message(payload.ticketId, chat_id, message_id)
            elif error and (
                "kicked" in error.lower()
                or "not found" in error.lower()
                or "chat not found" in error.lower()
                or "bot is not a member" in error.lower()
            ):
                await remove_chat(chat_id)

    if sent_count == 0:
        raise HTTPException(
            status_code=502,
            detail="Не удалось отправить сообщение ни в один чат",
        )
    return sent_count


def _handle_my_chat_member(update: dict) -> None:
    member_update = update.get("my_chat_member")
    if not member_update:
        return

    chat = member_update.get("chat", {})
    if not _is_group_chat(chat):
        return

    chat_id = chat.get("id")
    if chat_id is None:
        return

    new_status = member_update.get("new_chat_member", {}).get("status")
    if new_status in ACTIVE_MEMBER_STATUSES:
        asyncio.create_task(add_chat(int(chat_id)))
    elif new_status in INACTIVE_MEMBER_STATUSES:
        asyncio.create_task(remove_chat(int(chat_id)))


def _handle_start_command(update: dict) -> None:
    message = update.get("message")
    if not message:
        return

    chat = message.get("chat", {})
    if not _is_group_chat(chat):
        return

    text = (message.get("text") or "").strip()
    if not text.startswith("/start"):
        return

    chat_id = chat.get("id")
    if chat_id is not None:
        asyncio.create_task(add_chat(int(chat_id)))


async def _handle_callback_query(update: dict, settings: Settings) -> None:
    callback = update.get("callback_query")
    if not callback:
        return

    data = callback.get("data") or ""
    callback_id = callback.get("id")
    message = callback.get("message", {})
    message_text = message.get("text", "")
    chat_id = message.get("chat", {}).get("id")
    message_id = message.get("message_id")

    if not (data.startswith("take:") or data.startswith("done:")):
        return

    try:
        ticket_id = int(data.split(":", 1)[1])
    except (IndexError, ValueError):
        return

    extra_messages: dict[int, int] | None = None
    if chat_id is not None and message_id is not None:
        extra_messages = {int(chat_id): int(message_id)}
        await save_ticket_message(ticket_id, int(chat_id), int(message_id))

    if data.startswith("done:"):
        await _update_all_ticket_buttons(
            ticket_id, message_text, settings, extra_messages=extra_messages
        )
        try:
            async with httpx.AsyncClient(timeout=5.0, proxy=settings.telegram_proxy) as client:
                await _telegram_api(client, settings.telegram_bot_token, "answerCallbackQuery",
                    json_body={"callback_query_id": callback_id, "text": "Уже обработано"})
        except Exception:
            pass
        return

    spring_url = settings.spring_app_url.rstrip("/")
    answer_text = "Ошибка на сервере Spring"
    show_alert = True

    try:
        async with httpx.AsyncClient(timeout=20.0) as client:
            response = await client.post(f"{spring_url}/api/tickets/{ticket_id}/take-in-work")

        if response.status_code == 200:
            answer_text = "Письмо отправлено пользователю"
            show_alert = False
            await _update_all_ticket_buttons(
                ticket_id, message_text, settings, extra_messages=extra_messages
            )

        try:
            async with httpx.AsyncClient(timeout=10.0, proxy=settings.telegram_proxy) as tg_client:
                await _telegram_api(tg_client, settings.telegram_bot_token, "answerCallbackQuery",
                    json_body={
                        "callback_query_id": callback_id,
                        "text": answer_text,
                        "show_alert": show_alert,
                    })
        except Exception:
            pass

    except Exception as e:
        print(f"Общая ошибка обработки кнопки: {e}")
def _process_update(update: dict) -> None:
    if "my_chat_member" in update:
        _handle_my_chat_member(update)
    if "message" in update:
        _handle_start_command(update)
    if "callback_query" in update:
        asyncio.create_task(_handle_callback_query(update, get_settings()))


async def poll_telegram_updates(settings: Settings) -> None:
    offset: int | None = None
    token = settings.telegram_bot_token

    async with httpx.AsyncClient(timeout=40.0, proxy=settings.telegram_proxy) as client:
        while True:
            try:
                params: dict = {"timeout": 30}
                if offset is not None:
                    params["offset"] = offset

                data = await _telegram_api(client, token, "getUpdates", params=params)
                for update in data.get("result", []):
                    offset = update["update_id"] + 1
                    _process_update(update)
            except asyncio.CancelledError:
                raise
            except HTTPException:
                await asyncio.sleep(5)
            except Exception:
                await asyncio.sleep(5)


@asynccontextmanager
async def lifespan(app: FastAPI):
    global _polling_task, _cleanup_task
    settings = get_settings()
    await init_chats()
    await init_ticket_messages()
    removed = await cleanup_expired_ticket_messages(settings.ticket_messages_ttl_days)
    if removed:
        print(
            f"TTL cleanup при старте: удалено {removed} тикет(ов) "
            f"(старше {settings.ticket_messages_ttl_days} дн.)"
        )
    _polling_task = asyncio.create_task(poll_telegram_updates(settings))
    _cleanup_task = asyncio.create_task(run_ticket_messages_cleanup_loop(settings))
    yield
    if _cleanup_task is not None:
        _cleanup_task.cancel()
        try:
            await _cleanup_task
        except asyncio.CancelledError:
            pass
        _cleanup_task = None
    if _polling_task is not None:
        _polling_task.cancel()
        try:
            await _polling_task
        except asyncio.CancelledError:
            pass
        _polling_task = None


app = FastAPI(title="Telegram Notifier", lifespan=lifespan)


@app.get("/health")
async def health() -> dict[str, str]:
    return {"status": "ok"}


@app.get("/chats")
async def list_chats() -> dict:
    chats = sorted(await load_chats())
    return {"chats": chats, "count": len(chats)}


@app.post("/notify")
async def notify(payload: NotifyRequest) -> dict:
    settings = get_settings()
    sent_count = await broadcast_message(payload, settings)
    return {
            "status": "success",
            "sent_to_count": sent_count,
            "details": f"Message delivered to {sent_count} chats"
        }
