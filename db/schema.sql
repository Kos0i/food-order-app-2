PRAGMA foreign_keys = ON;
BEGIN;
CREATE TABLE clients (
    client_id INTEGER PRIMARY KEY,
    telegram_id INTEGER NOT NULL UNIQUE CHECK (telegram_id > 0),
    name TEXT NOT NULL CHECK (length(trim(name)) BETWEEN 1 AND 50),
    phone TEXT NOT NULL CHECK (length(trim(phone)) >= 10),
    registered_at TEXT NOT NULL CHECK (length(registered_at) = 16 AND datetime(registered_at) IS NOT NULL AND strftime('%Y-%m-%d %H:%M',registered_at) = registered_at)
) STRICT;

CREATE TABLE menu_categories (
    category_id INTEGER PRIMARY KEY,
    name TEXT NOT NULL UNIQUE CHECK (length(trim(name)) > 0)
) STRICT;
CREATE TABLE menu_items (
    item_id INTEGER PRIMARY KEY,
    category_id INTEGER NOT NULL REFERENCES menu_categories ON DELETE RESTRICT,
    name TEXT NOT NULL CHECK (length(trim(name)) > 0),
    price_kop INTEGER NOT NULL CHECK (price_kop >= 0),
    cooking_minutes INTEGER NOT NULL CHECK (cooking_minutes BETWEEN 1 AND 1440),
    is_available INTEGER NOT NULL CHECK (is_available IN (0,1))
) STRICT;
CREATE TABLE order_statuses (
    status_id INTEGER PRIMARY KEY,
    code TEXT NOT NULL UNIQUE,
    title TEXT NOT NULL UNIQUE,
    CHECK (code = CASE status_id WHEN 1 THEN 'NEW' WHEN 2 THEN 'CONFIRMED'
                    WHEN 3 THEN 'COOKING' WHEN 4 THEN 'ON_THE_WAY'
                    WHEN 5 THEN 'DELIVERED' WHEN 6 THEN 'CANCELLED' ELSE '' END
           AND status_id BETWEEN 1 AND 6)
) STRICT;
CREATE TABLE couriers (
    courier_id INTEGER PRIMARY KEY,
    name TEXT NOT NULL CHECK (length(trim(name)) > 0),
    phone TEXT NOT NULL CHECK (length(trim(phone)) >= 10)
) STRICT;
CREATE TABLE orders (
    order_id INTEGER PRIMARY KEY,
    client_id INTEGER NOT NULL REFERENCES clients ON DELETE RESTRICT,
    status_id INTEGER NOT NULL REFERENCES order_statuses ON DELETE RESTRICT,
    courier_id INTEGER REFERENCES couriers ON DELETE RESTRICT,
    created_at TEXT NOT NULL CHECK (length(created_at) = 16 AND datetime(created_at) IS NOT NULL AND strftime('%Y-%m-%d %H:%M',created_at) = created_at),
    total_kop INTEGER NOT NULL CHECK (total_kop >= 0),
    estimated_minutes INTEGER NOT NULL CHECK (estimated_minutes >= 0),
    CHECK ((status_id IN (1,2,6) AND courier_id IS NULL) OR status_id = 3
           OR (status_id IN (4,5) AND courier_id IS NOT NULL))
) STRICT;
CREATE TABLE order_lines (
    order_id INTEGER NOT NULL REFERENCES orders ON DELETE CASCADE,
    item_id INTEGER NOT NULL REFERENCES menu_items ON DELETE RESTRICT,
    quantity INTEGER NOT NULL CHECK (quantity BETWEEN 1 AND 20),
    unit_price_kop INTEGER NOT NULL CHECK (unit_price_kop >= 0),
    PRIMARY KEY (order_id,item_id)
) STRICT;
CREATE INDEX ix_menu_category ON menu_items(category_id);
CREATE INDEX ix_lines_item ON order_lines(item_id);
CREATE INDEX ix_orders_client_status ON orders(client_id,status_id);
CREATE INDEX ix_orders_courier ON orders(courier_id);
CREATE INDEX ix_kitchen_queue ON orders(created_at,order_id) WHERE status_id IN (1,2,3);
CREATE UNIQUE INDEX ux_courier_active ON orders(courier_id)
    WHERE courier_id IS NOT NULL AND status_id IN (3,4);
CREATE VIEW courier_availability AS
SELECT c.*, NOT EXISTS (
    SELECT 1 FROM orders o WHERE o.courier_id = c.courier_id AND o.status_id IN (3,4)
) AS is_free FROM couriers c;
COMMIT;
