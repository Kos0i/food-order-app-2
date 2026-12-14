"""
Telegram-бот сети фастфуд-ресторанов.

Стиль реализации — процедурный: состояние хранится в обычных модульных
словарях, вся логика оформлена как набор функций-обработчиков, без классов.
Вся "тяжёлая" обработка данных (пользователи, заказы, статусы, расчёт времени
доставки) вынесена на Java-бэкенд и вызывается через api_client.py.

Запуск:
    export TELEGRAM_BOT_TOKEN="ваш_токен_от_BotFather"
    export FASTFOOD_BACKEND_URL="http://localhost:8080"   # необязательно, это значение по умолчанию
    python bot.py
"""

import telebot
from telebot import types

import api_client
from api_client import BackendError
from config import BOT_TOKEN

bot = telebot.TeleBot(BOT_TOKEN, parse_mode="HTML")

# ---------------------------------------------------------------------------
# Состояние в памяти процесса (для базовой версии этого достаточно;
# при масштабировании стоит перенести в Redis/БД).
# ---------------------------------------------------------------------------

# Корзина текущего заказа: {chat_id: {item_id: quantity}}
carts = {}

# Кэш меню, чтобы не дёргать бэкенд на каждый клик по кнопке
menu_cache = {"items": None}


# ---------------------------------------------------------------------------
# Вспомогательные функции
# ---------------------------------------------------------------------------

def get_menu_items():
    """Возвращает меню, при необходимости запрашивая его у бэкенда один раз."""
    if menu_cache["items"] is None:
        menu_cache["items"] = api_client.get_menu()
    return menu_cache["items"]


def find_menu_item(item_id):
    for item in get_menu_items():
        if item["id"] == item_id:
            return item
    return None


def get_cart(chat_id):
    return carts.setdefault(chat_id, {})


def cart_total_text(chat_id):
    cart = get_cart(chat_id)
    if not cart:
        return "Корзина пуста."
    lines = ["<b>Ваша корзина:</b>"]
    total = 0.0
    for item_id, quantity in cart.items():
        item = find_menu_item(item_id)
        if item is None:
            continue
        subtotal = item["price"] * quantity
        total += subtotal
        lines.append(f"• {item['name']} × {quantity} = {subtotal:.0f} ₽")
    lines.append(f"\n<b>Итого: {total:.2f} ₽</b>")
    return "\n".join(lines)


def build_menu_keyboard(chat_id):
    keyboard = types.InlineKeyboardMarkup(row_width=1)
    cart = get_cart(chat_id)
    for item in get_menu_items():
        qty = cart.get(item["id"], 0)
        label = f"{item['name']} — {item['price']:.0f} ₽"
        if qty:
            label += f"  (в корзине: {qty})"
        keyboard.add(types.InlineKeyboardButton(label, callback_data=f"add:{item['id']}"))
    keyboard.add(types.InlineKeyboardButton("🛒 Корзина", callback_data="show_cart"))
    if cart:
        keyboard.add(types.InlineKeyboardButton("✅ Оформить заказ", callback_data="checkout"))
        keyboard.add(types.InlineKeyboardButton("🗑 Очистить корзину", callback_data="clear_cart"))
    return keyboard


def build_main_menu_keyboard():
    keyboard = types.InlineKeyboardMarkup(row_width=1)
    keyboard.add(types.InlineKeyboardButton("📝 Регистрация", callback_data="start_register"))
    keyboard.add(types.InlineKeyboardButton("🍔 Меню и заказ", callback_data="open_menu"))
    keyboard.add(types.InlineKeyboardButton("📦 Статус заказа", callback_data="check_status"))
    return keyboard


# ---------------------------------------------------------------------------
# /start и главное меню
# ---------------------------------------------------------------------------

@bot.message_handler(commands=["start", "help"])
def handle_start(message):
    text = (
        "Привет! 👋 Это бот сети фастфуд-ресторанов.\n\n"
        "Здесь можно зарегистрироваться, сделать заказ и отследить его статус."
    )
    bot.send_message(message.chat.id, text, reply_markup=build_main_menu_keyboard())


@bot.callback_query_handler(func=lambda c: c.data == "start_register")
def callback_start_register(call):
    bot.answer_callback_query(call.id)
    begin_registration(call.message.chat.id)


@bot.callback_query_handler(func=lambda c: c.data == "open_menu")
def callback_open_menu(call):
    bot.answer_callback_query(call.id)
    show_menu(call.message.chat.id)


@bot.callback_query_handler(func=lambda c: c.data == "check_status")
def callback_check_status(call):
    bot.answer_callback_query(call.id)
    send_order_status(call.message.chat.id)


# ---------------------------------------------------------------------------
# Регистрация пользователя
# ---------------------------------------------------------------------------

@bot.message_handler(commands=["register"])
def handle_register_command(message):
    begin_registration(message.chat.id)


def begin_registration(chat_id):
    msg = bot.send_message(chat_id, "Как вас зовут? Введите имя:")
    bot.register_next_step_handler(msg, process_name_step)


def process_name_step(message):
    chat_id = message.chat.id
    name = message.text.strip()
    if not name:
        msg = bot.send_message(chat_id, "Имя не может быть пустым. Введите имя ещё раз:")
        bot.register_next_step_handler(msg, process_name_step)
        return

    msg = bot.send_message(chat_id, "Отлично! Теперь введите номер телефона для доставки:")
    bot.register_next_step_handler(msg, process_phone_step, name)


def process_phone_step(message, name):
    chat_id = message.chat.id
    phone = message.text.strip()

    try:
        api_client.register_user(telegram_id=chat_id, name=name, phone=phone)
    except BackendError as exc:
        bot.send_message(chat_id, f"Не получилось зарегистрироваться: {exc}")
        return

    bot.send_message(
        chat_id,
        f"Готово, {name}! Вы зарегистрированы. Теперь можно оформить заказ.",
        reply_markup=build_main_menu_keyboard(),
    )


# ---------------------------------------------------------------------------
# Меню и оформление заказа
# ---------------------------------------------------------------------------

@bot.message_handler(commands=["menu", "order"])
def handle_menu_command(message):
    show_menu(message.chat.id)


def show_menu(chat_id):
    try:
        get_menu_items()
    except BackendError as exc:
        bot.send_message(chat_id, f"Не получилось загрузить меню: {exc}")
        return
    bot.send_message(
        chat_id,
        "Выберите блюда (можно нажимать несколько раз, чтобы увеличить количество):",
        reply_markup=build_menu_keyboard(chat_id),
    )


@bot.callback_query_handler(func=lambda c: c.data.startswith("add:"))
def callback_add_item(call):
    chat_id = call.message.chat.id
    item_id = call.data.split(":", 1)[1]
    item = find_menu_item(item_id)
    if item is None:
        bot.answer_callback_query(call.id, "Такой позиции больше нет в меню.")
        return

    cart = get_cart(chat_id)
    cart[item_id] = cart.get(item_id, 0) + 1

    bot.answer_callback_query(call.id, f"Добавлено: {item['name']}")
    bot.edit_message_reply_markup(chat_id, call.message.message_id, reply_markup=build_menu_keyboard(chat_id))


@bot.callback_query_handler(func=lambda c: c.data == "show_cart")
def callback_show_cart(call):
    bot.answer_callback_query(call.id)
    bot.send_message(call.message.chat.id, cart_total_text(call.message.chat.id))


@bot.callback_query_handler(func=lambda c: c.data == "clear_cart")
def callback_clear_cart(call):
    carts[call.message.chat.id] = {}
    bot.answer_callback_query(call.id, "Корзина очищена")
    bot.edit_message_reply_markup(
        call.message.chat.id, call.message.message_id, reply_markup=build_menu_keyboard(call.message.chat.id)
    )


@bot.callback_query_handler(func=lambda c: c.data == "checkout")
def callback_checkout(call):
    chat_id = call.message.chat.id
    cart = get_cart(chat_id)

    if not cart:
        bot.answer_callback_query(call.id, "Корзина пуста")
        return

    items_payload = [{"item_id": item_id, "quantity": qty} for item_id, qty in cart.items()]

    try:
        order = api_client.create_order(telegram_id=chat_id, items=items_payload)
    except BackendError as exc:
        bot.answer_callback_query(call.id)
        if exc.status_code == 403:
            bot.send_message(chat_id, "Сначала нужно зарегистрироваться — нажмите «Регистрация» в главном меню.")
        else:
            bot.send_message(chat_id, f"Не получилось оформить заказ: {exc}")
        return

    carts[chat_id] = {}
    bot.answer_callback_query(call.id, "Заказ оформлен!")
    bot.send_message(
        chat_id,
        "✅ Заказ №{order_id} оформлен на сумму {total:.2f} ₽.\n"
        "Ориентировочное время доставки: {minutes} мин.\n\n"
        "Статус можно проверить командой /status.".format(
            order_id=order["order_id"],
            total=order["total_price"],
            minutes=order["estimated_minutes"],
        ),
    )


# ---------------------------------------------------------------------------
# Статус заказа
# ---------------------------------------------------------------------------

@bot.message_handler(commands=["status"])
def handle_status_command(message):
    send_order_status(message.chat.id)


def send_order_status(chat_id):
    try:
        status = api_client.get_order_status(telegram_id=chat_id)
    except BackendError as exc:
        if exc.status_code == 404:
            bot.send_message(chat_id, "У вас пока нет заказов.")
        else:
            bot.send_message(chat_id, f"Не получилось получить статус: {exc}")
        return

    text = (
        f"📦 Заказ №{status['order_id']}\n"
        f"Статус: <b>{status['status_description']}</b>\n"
        f"Осталось примерно: {status['remaining_minutes']} мин.\n"
        f"Сумма заказа: {status['total_price']:.2f} ₽"
    )
    bot.send_message(chat_id, text)


# ---------------------------------------------------------------------------
# Точка входа
# ---------------------------------------------------------------------------

if __name__ == "__main__":
    if not BOT_TOKEN:
        raise SystemExit(
            "Не задан TELEGRAM_BOT_TOKEN. Установите переменную окружения перед запуском:\n"
            '  export TELEGRAM_BOT_TOKEN="ваш_токен_от_BotFather"'
        )
    print("Бот запущен, ожидаю сообщения...")
    bot.infinity_polling()
