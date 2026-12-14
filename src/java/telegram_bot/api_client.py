"""
Клиент для обращения к Java-бэкенду обработки данных.

Стиль намеренно процедурный: набор независимых функций, каждая из которых
делает один HTTP-запрос и возвращает обычный dict/list. Никакого состояния
модуль не хранит — вся логика хранения данных находится на стороне Java.
"""

import requests

from config import BACKEND_URL, BACKEND_TIMEOUT


class BackendError(Exception):
    """Ошибка обращения к бэкенду: сетевая проблема или бизнес-ошибка (400/403/404/...)."""

    def __init__(self, message, status_code=None):
        super().__init__(message)
        self.status_code = status_code


def _request(method, path, **kwargs):
    """Общая обёртка для HTTP-запросов к бэкенду с единообразной обработкой ошибок."""
    url = BACKEND_URL + path
    try:
        response = requests.request(method, url, timeout=BACKEND_TIMEOUT, **kwargs)
    except requests.exceptions.RequestException as exc:
        raise BackendError(f"Не удалось связаться с сервером обработки данных: {exc}")

    try:
        data = response.json()
    except ValueError:
        data = {}

    if response.status_code >= 400:
        message = data.get("error", f"Ошибка бэкенда (код {response.status_code})")
        raise BackendError(message, status_code=response.status_code)

    return data


def get_menu():
    """Возвращает список позиций меню: [{"id", "name", "price", "cooking_minutes"}, ...]"""
    return _request("GET", "/menu")


def register_user(telegram_id, name, phone):
    """Регистрирует (или обновляет) пользователя. Возвращает данные пользователя."""
    payload = {"telegram_id": telegram_id, "name": name, "phone": phone}
    return _request("POST", "/register", json=payload)


def create_order(telegram_id, items):
    """
    Оформляет заказ.
    items — список словарей вида {"item_id": "burger_classic", "quantity": 2}.
    Возвращает {"order_id", "status", "status_description", "estimated_minutes", "total_price"}.
    """
    payload = {"telegram_id": telegram_id, "items": items}
    return _request("POST", "/order", json=payload)


def get_order_status(order_id=None, telegram_id=None):
    """
    Возвращает статус заказа по order_id, либо (если order_id не задан) — последний
    заказ пользователя по telegram_id.
    """
    params = {}
    if order_id:
        params["order_id"] = order_id
    if telegram_id:
        params["telegram_id"] = telegram_id
    return _request("GET", "/status", params=params)
