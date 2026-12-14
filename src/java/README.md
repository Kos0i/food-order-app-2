# КТ4. Обработка заказов ресторана

Программа регистрирует покупателя, проверяет корзину, рассчитывает стоимость и время доставки, оформляет заказ, назначает курьера, меняет статус и сообщает остаток времени. Исходный сценарий КТ3 читается из JSON. Рабочие данные находятся в файле SQLite, путь к которому задаёт `--db`.

## Среда

Использованы OpenJDK 21.0.13.1 (компилятор javac того же JDK), Python 3.12.16 и SQLite 3.53.1 из стандартного модуля Python `sqlite3`. Нужны JDK 21 и Python 3.11+ с SQLite 3.37+ для таблиц STRICT. Сборку выполняет javac, зависимости для основной программы скачивать не требуется. Python также входит в исходный стек Telegram-клиента. Java передаёт SQL и параметры отдельными полями локальному процессу Python, который удерживает одно соединение с БД до конца операции. Учётные данные СУБД для файловой базы не требуются.

## Сборка и контрольный сценарий

Распакуйте ZIP целиком. Следующие команды выполняются из его корня. В Windows PowerShell используйте `python` или `py -3`, в Linux и macOS при необходимости замените `python` на `python3`.

```text
cd src/java
java -version
python -c "import sys,sqlite3; print(sys.version,sqlite3.sqlite_version)"
python run.py build
python run.py --db demo.db init
python run.py --db demo.db demo
python run.py --db demo.db check
python run.py test
```

Команда `init` создаёт **новый** файл, выполняет сначала `../../db/schema.sql`, затем `../../db/seed.sql`. В нём 7 заказов, 14 строк и 3 свободных курьера. Для повторения сценария с исходным состоянием укажите новое имя файла. В графическом SQL-клиенте выберите SQLite, откройте новый файл и выполните те же скрипты в том же порядке. В каждом новом SQL-сеансе выполните `PRAGMA foreign_keys = ON;`.

Шаг 5 сценария создаёт заказ № 8 на 999,30 ₽ с прогнозом 49 минут. Шаг 6 создаёт заказ № 9 на 406,60 ₽. Ошибки шагов 2–4 и 10–12 заложены в сценарий. После шага 17 SQL-проверка показывает для заказа № 8 статус DELIVERED, курьера № 1 и три строки заказа. По запросу `PRAGMA foreign_key_check` возвращается 0 строк. Запуск `check` выполняет все запросы из `../../db/queries.sql`.

## Один заказ вручную

Для примера используется отдельная БД. Опции `--db` и `--at` ставятся перед командой. Аргумент состава — пара `ID_блюда:количество`. Без `--at` берётся локальное время до минут.

```text
python run.py --db manual.db init
python run.py --db manual.db --at "2026-11-02 11:58" register 3003 "Мария Соколова" "+7 911 222-33-44"
python run.py --db manual.db menu
python run.py --db manual.db --at "2026-11-02 12:00" create 3003 1:3 3:1 5:2
python run.py --db manual.db update 8 CONFIRMED
python run.py --db manual.db update 8 COOKING
python run.py --db manual.db assign 8
python run.py --db manual.db update 8 ON_THE_WAY
python run.py --db manual.db update 8 DELIVERED
python run.py --db manual.db --at "2026-11-02 12:36" status 8
python run.py --db manual.db latest 3003
```

Результат оформления содержит `subtotal=1074.00`, `volume_discount=74.70`, `total_price=999.30`, `estimated_minutes=49`. Последний запрос статуса возвращает `DELIVERED` и `remaining_minutes=0`. Каждая команда запускает отдельную JVM. Код завершения одиночной операции: 0 — успех, 2 — неверные данные или нарушение правила, 3 — ошибка доступа к БД. При повторном оформлении создаётся следующий заказ.

Для самостоятельной сборки из `src/java` выполните:

```text
javac -encoding UTF-8 -d out Domain.java Pricing.java Repository.java Sqlite.java Restaurant.java Json.java Main.java
```

## Повторение проверок

Исходники тестов — `src/test/integration.py` относительно этой папки. `python run.py test` заново компилирует Java, запускает 17 сценариев на отдельных временных базах и выводит `FACT` с ожидаемыми и полученными значениями. Полный протокол находится в `../../tests/test_cases.md`. Сообщение `test: second line` в сценарии T-12 создаёт тестовый триггер. Критерий окончания всего комплекта — `Ran 17 tests` и `OK`. Для выборочного запуска сначала соберите приложение, затем выполните, например, `python src/test/integration.py RestaurantChecks.test_12_rollback`. Проверки процедурной версии из КТ2 запускаются командой `python ../selftest.py`.

## Telegram-клиент из полного приложения

После сборки и `init` команда `python run.py --db manual.db serve 8080` запускает локальный HTTP-интерфейс на 127.0.0.1. Поддерживаются `GET /menu`, `POST /register`, `POST /order` и `GET /status` по order_id или telegram_id. Выбранные блюда передаются строковыми ID из ответа меню. Расчёты и операции выполняет тот же Java-код, что и в консоли. Статусы меняют кухня и диспетчер командами `update` и `assign`. Получение меню можно проверить в браузере по адресу http://127.0.0.1:8080/menu. Сценарий T-17 проверяет HTTP без подключения к Telegram.

Для переписки с ботом дополнительно установите `python -m pip install -r telegram_bot/requirements.txt` и задайте в своей среде `TELEGRAM_BOT_TOKEN`, полученный от BotFather. Во втором терминале из `src/java` выполните `python telegram_bot/bot.py`. Адрес HTTP-приложения при необходимости задаётся через `FASTFOOD_BACKEND_URL`. Для зачётного прогона достаточно локальной консоли.

## Физическая диаграмма

Файл `../../models/er_physical.drawio` открывается в diagrams.net: таблицы, атрибуты и связи редактируются отдельно. Текстовый исходник тех же таблиц и связей — `../../models/er_physical.dot`. Из корня архива для воспроизведения PNG выполните `neato -n2 -Gdpi=170 -Tpng models/er_physical.dot -o models/er_physical.png`. Ключ `-n2` сохраняет заданные координаты таблиц. Для запуска приложения Graphviz не требуется.
