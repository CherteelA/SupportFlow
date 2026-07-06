import asyncio
import json
from contextlib import asynccontextmanager
from pathlib import Path

import httpx
from dotenv import load_dotenv
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel
from pydantic_settings import BaseSettings, SettingsConfigDict

load_dotenv(override=True)

TELEGRAM_API_BASE = "https://api.telegram.org/bot{token}"
CHATS_FILE = Path(__file__).parent / "chats.json"
GROUP_CHAT_TYPES = frozenset({"group", "supergroup"})
ACTIVE_MEMBER_STATUSES = frozenset({"member", "administrator", "restricted"})
INACTIVE_MEMBER_STATUSES = frozenset({"left", "kicked"})

_chats_lock = asyncio.Lock()
_registered_chats: set[int] = set()
_polling_task: asyncio.Task | None = None


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8",
        extra="ignore")

    telegram_bot_token: str
    telegram_chat_id: str | None = None
    port: int = 5000
    telegram_proxy: str | None = None
    spring_app_url: str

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


async def init_chats(settings: Settings) -> None:
    async with _chats_lock:
        _registered_chats.clear()
        _registered_chats.update(_load_chats_from_file())
        if settings.telegram_chat_id:
            _registered_chats.add(int(settings.telegram_chat_id))
            _save_chats_to_file(_registered_chats)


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


def _is_group_chat(chat: dict) -> bool:
    return chat.get("type") in GROUP_CHAT_TYPES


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
) -> tuple[bool, str | None]:
    url = f"{TELEGRAM_API_BASE.format(token=token)}/sendMessage"
    body: dict = {"chat_id": chat_id, "text": text}
    if ticket_id is not None:
        body["reply_markup"] = _take_in_work_keyboard(ticket_id)
    try:
        response = await client.post(url, json=body)
    except httpx.RequestError:
        return False, "request_failed"

    try:
        data = response.json()
    except ValueError:
        return False, "invalid_response"

    if data.get("ok"):
        return True, None

    description = data.get("description", "unknown error")
    error_code = data.get("error_code")
    if error_code in (400, 403):
        return False, description
    return False, description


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
            success, error = await send_telegram_message_to_chat(
                client, settings.telegram_bot_token, chat_id, text, payload.ticketId
            )
            if success:
                sent_count += 1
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


    if data.startswith("done:"):
        try:
            async with httpx.AsyncClient(timeout=5.0, proxy=settings.telegram_proxy) as client:
                await _telegram_api(client, settings.telegram_bot_token, "answerCallbackQuery",
                    json_body={"callback_query_id": callback_id, "text": "Уже обработано"})
        except Exception:
            pass
        return

    if not data.startswith("take:"):
        return

    ticket_id = data.split(":", 1)[1]
    spring_url = settings.spring_app_url.rstrip("/")

    try:

        async with httpx.AsyncClient(timeout=20.0) as client:
            response = await client.post(f"{spring_url}/api/tickets/{ticket_id}/take-in-work")

            if response.status_code == 200:
                answer_text = "Письмо отправлено пользователю"
                show_alert = False


                message = callback.get("message", {})
                chat_id = message.get("chat", {}).get("id")
                message_id = message.get("message_id")

                if chat_id and message_id:
                    try:
                        async with httpx.AsyncClient(timeout=10.0, proxy=settings.telegram_proxy) as tg_client:
                            await _telegram_api(tg_client, settings.telegram_bot_token, "editMessageText",
                                json_body={
                                    "chat_id": chat_id,
                                    "message_id": message_id,
                                    "text": message.get("text", ""),
                                    "reply_markup": {
                                        "inline_keyboard": [[{"text": "✅ Отправлено", "callback_data": f"done:{ticket_id}"}]]
                                    },
                                })
                    except HTTPException as e:
                        if "message is not modified" in str(e.detail).lower():
                            pass
                        else:
                            print(f"Ошибка обновления кнопки: {e}")
            else:
                answer_text = "Ошибка на сервере Spring"
                show_alert = True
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
    global _polling_task
    settings = get_settings()
    await init_chats(settings)
    _polling_task = asyncio.create_task(poll_telegram_updates(settings))
    yield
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
