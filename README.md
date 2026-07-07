# SupportFlow Project

Комплексная система для автоматизации службы поддержки. Система включает в себя:
*   Автоматическое чтение почты (IMAP).
*   Интеграцию с Google Sheets для логирования обращений.
*   Уведомления в Telegram через отдельный микросервис на Python.
*   Интеграцию с Jira (реализована через Mock-объект внутри системы).

---

## 📋 Предварительная настройка

Перед запуском необходимо настроить доступы к внешним сервисам.

### 1. Почта (Mail App Password)
Для того чтобы Spring Boot мог работать с вашей почтой (например, Gmail):
1. Включите **двухфакторную аутентификацию** в настройках Google аккаунта.
2. Перейдите в раздел **Пароли приложений (App Passwords)**.
3. Создайте новый пароль для "Почты".
4. Полученный код (16 символов) запишите в переменную `MAIL_APP_PASSWORD`.

### 2. Google Sheets API (Google Agent)
1. Создайте сервисный аккаунт в [Google Cloud Console](https://console.cloud.google.com/).
2. Скачайте ключ доступа в формате **JSON**.
3. **Важно:** Положите этот файл в папку проекта по пути: `src/main/resources/`.
4. В файле `.env` укажите имя этого файла с префиксом `classpath:`.
   *Пример:* `PATH_JSON_GOOGLE_AGENT=classpath:testtable-500409-550cc043817d.json`
5. **Доступ:** Откройте вашу Google Таблицу и добавьте почтовый адрес сервисного аккаунта (из JSON файла) в список редакторов.

### 3. Telegram Бот
1. Создайте бота через [@BotFather](https://t.me/botfather) и получите **API Token**.
2. Вставьте его в переменную `TELEGRAM_BOT_TOKEN`.
3. Логика уведомлений обрабатывается автоматически сервисом `telegram-notifier`.

---

## ⚙️ Переменные окружения (.env)

Создайте файл `.env` в корне проекта (рядом с `docker-compose.yml`). Ниже приведены настройки, оптимизированные для работы внутри **Docker**:

### Python Service (telegram-notifier)
| Ключ | Описание | Значение для Docker |
| :--- | :--- | :--- |
| **TELEGRAM_BOT_TOKEN** | Токен вашего бота | `8817885406:AAHV5K...` |
| **TELEGRAM_PORT** | Порт сервиса уведомлений | `5000` |
| **SPRING_APP_URL** | URL Java приложения | `http://java-app:8080` |
| **TELEGRAM_PROXY** | Прокси для Telegram (VPN) | `http://host.docker.internal:10809` |

### Java Service (SupportFlow)
| Ключ | Описание | Значение для Docker |
| :--- | :--- | :--- |
| **DB_URL** | Путь к базе данных PostgreSQL | `jdbc:postgresql://db:5432/postgres` |
| **DB_USERNAME** | Логин базы данных | `postgres` |
| **DB_PASSWORD** | Пароль базы данных | `2026` |
| **PORT** | Порт приложения | `8080` |
| **MAIL_GOOGLE_SERVER** | SMTP сервер | `smtp.gmail.com` |
| **MAIL_SEND_PORT** | SMTP порт | `587` |
| **MAIL_READ_SERVER** | IMAP сервер | `imap.gmail.com` |
| **MAIL_READ_PORT** | IMAP порт | `993` |
| **EMAIL** | Почта поддержки | `praktikatest3@gmail.com` |
| **MAIL_APP_PASSWORD** | Пароль приложения (п.1) | `opbgixpettvmriqr` |
| **GOOGLE_SHEETS_ID_TABLE**| ID таблицы Google Sheets | `1qhZ23Ybfx73...` |
| **PATH_JSON_GOOGLE_AGENT**| Путь к JSON ключу | `classpath:your-key-name.json` |
| **JIRA_URL_MOCK** | Ссылка на Mock Jira | `http://java-app:8080/api/mock/jira` |
| **TELEGRAM_SERVICE_URL** | Ссылка на Python-сервис | `http://python-app:5000/notify` |

---

## 🚀 Запуск проекта через Docker

Система полностью контейнеризирована. Для запуска всех сервисов (Java, Python, PostgreSQL) одной командой:

1. Откройте терминал в корневой папке проекта.
2. Выполните команду сборки и запуска:
   ```bash
   docker-compose up --build