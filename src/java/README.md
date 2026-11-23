# Обработка заказов ресторана

Консольная ООП-версия на Java 21. Входные файлы `data/seed.json` и `data/scenario.json` совпадают с файлами КТ2. Данные хранятся в памяти в течение одного запуска. Gson 2.14.0 нужен для чтения JSON.

## Сборка и запуск в Windows PowerShell

Откройте терминал в `src/java`. Нужен JDK 21 с командами `javac` и `java` в PATH. Один раз получите Gson из Maven Central:

```powershell
New-Item -ItemType Directory -Force lib | Out-Null
Invoke-WebRequest https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.14.0/gson-2.14.0.jar -OutFile lib/gson.jar
```

Если Gson уже установлен, скопируйте его JAR в `lib/gson.jar`. Сборка и запуск:

```powershell
javac -encoding UTF-8 -cp lib/gson.jar -d out Domain.java Pricing.java Restaurant.java Main.java
java -cp "out;lib/gson.jar" Main
```

Два необязательных аргумента задают путь к базе и путь к сценарию соответственно. Для проверки на другой копии файлов:

```powershell
java -cp "out;lib/gson.jar" Main data/seed.json data/scenario.json
```

## Контрольный пример

После регистрации клиента 3003 вход шага 5 имеет вид:

```json
{"op":"create_order","at":"2026-11-02 12:00","telegram_id":3003,"lines":[{"item_id":1,"quantity":3},{"item_id":3,"quantity":1},{"item_id":5,"quantity":2}]}
```

Ожидаемый фрагмент вывода:

```text
[5] Оформить заказ (telegram_id=3003)
  OK: заказ №8, статус «Новый»
  Сумма: 1074.00 − скидка за количество 74.70 − скидка постоянного клиента 0.00 = 999.30 ₽
  Ориентировочное время доставки: 49 мин.
```

На шаге 6 заказ №9 получает скидку постоянного клиента 21.40 ₽ и стоит 406.60 ₽. Шаг 10 отклоняет переход «Новый» → «Доставлен». После шага 17 заказ №8 доставлен и остаток времени равен нулю. Для полной сверки запустите `python main.py` из папки процедурной версии КТ2 и сравните весь текст обоих запусков, включая итоговые девять заказов.
