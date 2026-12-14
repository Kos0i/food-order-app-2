-- 1. Заказы, получатели и назначенные курьеры. Деньги показаны в рублях.
SELECT o.order_id, c.telegram_id, s.code, o.total_kop / 100.0 AS total_rub,
       o.estimated_minutes, k.name AS courier
FROM orders o JOIN clients c USING (client_id) JOIN order_statuses s USING (status_id)
LEFT JOIN couriers k USING (courier_id) ORDER BY o.order_id;
-- 2. Снимки цен каждой строки и итог до скидок.
SELECT l.order_id, m.name, l.quantity, l.unit_price_kop,
       l.quantity*l.unit_price_kop AS line_kop
FROM order_lines l JOIN menu_items m USING (item_id) ORDER BY l.order_id,l.item_id;
-- 3. Доступность сотрудников после назначения и завершения заказа.
SELECT courier_id, name, is_free FROM courier_availability ORDER BY courier_id;
-- 4. Состав очереди в порядке поступления.
SELECT order_id, created_at, estimated_minutes FROM orders
WHERE status_id IN (1,2,3) ORDER BY created_at,order_id;
-- 5. Проверка ссылочной целостности. Ожидается пустой набор.
PRAGMA foreign_key_check;
