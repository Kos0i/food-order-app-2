"""
Конфигурация Telegram-бота.

Токен бота и адрес Java-бэкенда лучше не хранить в коде — здесь они читаются
из переменных окружения с разумными значениями по умолчанию для локальной разработки.
"""

import os

# Токен, который выдаёт @BotFather. Обязательно задайте его перед запуском:
BOT_TOKEN = os.environ.get("TELEGRAM_BOT_TOKEN", "")

# Адрес, на котором работает Java-бэкенд (см. java_backend/README.md)
BACKEND_URL = os.environ.get("FASTFOOD_BACKEND_URL", "http://localhost:8080")

# Таймаут запросов к бэкенду, секунды
BACKEND_TIMEOUT = 5
