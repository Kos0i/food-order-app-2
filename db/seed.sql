-- Исходные данные КТ2/КТ3; цены и суммы переведены в копейки.
PRAGMA foreign_keys = ON;
BEGIN;
INSERT INTO clients (client_id, telegram_id, name, phone, registered_at) VALUES (1, 2002, 'Олег Петров', '+7 900 111-22-33', '2026-10-01 09:00');

INSERT INTO menu_categories (category_id, name) VALUES (1, 'Бургеры');
INSERT INTO menu_categories (category_id, name) VALUES (2, 'Закуски');
INSERT INTO menu_categories (category_id, name) VALUES (3, 'Напитки');

INSERT INTO menu_items (item_id, category_id, name, price_kop, cooking_minutes, is_available) VALUES (1, 1, 'Классический бургер', 24900, 8, 1);
INSERT INTO menu_items (item_id, category_id, name, price_kop, cooking_minutes, is_available) VALUES (2, 1, 'Чизбургер', 27900, 8, 1);
INSERT INTO menu_items (item_id, category_id, name, price_kop, cooking_minutes, is_available) VALUES (3, 2, 'Картофель фри', 12900, 5, 1);
INSERT INTO menu_items (item_id, category_id, name, price_kop, cooking_minutes, is_available) VALUES (4, 2, 'Наггетсы (6 шт.)', 19900, 6, 1);
INSERT INTO menu_items (item_id, category_id, name, price_kop, cooking_minutes, is_available) VALUES (5, 3, 'Кола 0,5 л', 9900, 1, 1);
INSERT INTO menu_items (item_id, category_id, name, price_kop, cooking_minutes, is_available) VALUES (6, 3, 'Кофе', 14900, 3, 1);
INSERT INTO menu_items (item_id, category_id, name, price_kop, cooking_minutes, is_available) VALUES (7, 1, 'Двойной бургер', 34900, 10, 0);

INSERT INTO order_statuses (status_id, code, title) VALUES (1, 'NEW', 'Новый');
INSERT INTO order_statuses (status_id, code, title) VALUES (2, 'CONFIRMED', 'Подтверждён');
INSERT INTO order_statuses (status_id, code, title) VALUES (3, 'COOKING', 'Готовится');
INSERT INTO order_statuses (status_id, code, title) VALUES (4, 'ON_THE_WAY', 'Передан курьеру');
INSERT INTO order_statuses (status_id, code, title) VALUES (5, 'DELIVERED', 'Доставлен');
INSERT INTO order_statuses (status_id, code, title) VALUES (6, 'CANCELLED', 'Отменён');

INSERT INTO couriers (courier_id, name, phone) VALUES (1, 'Иван Смирнов', '+7 901 555-01-01');
INSERT INTO couriers (courier_id, name, phone) VALUES (2, 'Пётр Орлов', '+7 901 555-02-02');
INSERT INTO couriers (courier_id, name, phone) VALUES (3, 'Алексей Громов', '+7 901 555-03-03');

INSERT INTO orders (order_id, client_id, status_id, courier_id, created_at, total_kop, estimated_minutes) VALUES (1, 1, 5, 2, '2026-10-05 13:10', 34800, 23);
INSERT INTO orders (order_id, client_id, status_id, courier_id, created_at, total_kop, estimated_minutes) VALUES (2, 1, 5, 1, '2026-10-09 19:40', 55800, 23);
INSERT INTO orders (order_id, client_id, status_id, courier_id, created_at, total_kop, estimated_minutes) VALUES (3, 1, 5, 2, '2026-10-14 12:30', 34800, 21);
INSERT INTO orders (order_id, client_id, status_id, courier_id, created_at, total_kop, estimated_minutes) VALUES (4, 1, 5, 1, '2026-10-19 20:05', 75600, 28);
INSERT INTO orders (order_id, client_id, status_id, courier_id, created_at, total_kop, estimated_minutes) VALUES (5, 1, 5, 2, '2026-10-26 18:15', 50700, 23);
INSERT INTO orders (order_id, client_id, status_id, courier_id, created_at, total_kop, estimated_minutes) VALUES (6, 1, 3, NULL, '2026-11-02 11:50', 65265, 28);
INSERT INTO orders (order_id, client_id, status_id, courier_id, created_at, total_kop, estimated_minutes) VALUES (7, 1, 1, NULL, '2026-11-02 11:55', 51965, 34);

INSERT INTO order_lines (order_id, item_id, quantity, unit_price_kop) VALUES (1, 1, 1, 24900);
INSERT INTO order_lines (order_id, item_id, quantity, unit_price_kop) VALUES (1, 5, 1, 9900);
INSERT INTO order_lines (order_id, item_id, quantity, unit_price_kop) VALUES (2, 2, 2, 27900);
INSERT INTO order_lines (order_id, item_id, quantity, unit_price_kop) VALUES (3, 4, 1, 19900);
INSERT INTO order_lines (order_id, item_id, quantity, unit_price_kop) VALUES (3, 6, 1, 14900);
INSERT INTO order_lines (order_id, item_id, quantity, unit_price_kop) VALUES (4, 1, 2, 24900);
INSERT INTO order_lines (order_id, item_id, quantity, unit_price_kop) VALUES (4, 3, 2, 12900);
INSERT INTO order_lines (order_id, item_id, quantity, unit_price_kop) VALUES (5, 2, 1, 27900);
INSERT INTO order_lines (order_id, item_id, quantity, unit_price_kop) VALUES (5, 3, 1, 12900);
INSERT INTO order_lines (order_id, item_id, quantity, unit_price_kop) VALUES (5, 5, 1, 9900);
INSERT INTO order_lines (order_id, item_id, quantity, unit_price_kop) VALUES (6, 2, 2, 27900);
INSERT INTO order_lines (order_id, item_id, quantity, unit_price_kop) VALUES (6, 3, 1, 12900);
INSERT INTO order_lines (order_id, item_id, quantity, unit_price_kop) VALUES (7, 4, 2, 19900);
INSERT INTO order_lines (order_id, item_id, quantity, unit_price_kop) VALUES (7, 6, 1, 14900);

COMMIT;
