import com.google.gson.*;
import java.time.LocalDateTime;
import java.util.*;

class Restaurant {
    private final Map<Integer, Client> clients = new LinkedHashMap<>();
    private final Map<Integer, MenuItem> menu = new LinkedHashMap<>();
    private final Map<Integer, Status> statuses = new LinkedHashMap<>();
    private final Map<Integer, Courier> couriers = new LinkedHashMap<>();
    private final Map<Integer, Order> orders = new LinkedHashMap<>();
    private final Pricing pricing = new Pricing();
    private final Kitchen kitchen = new Kitchen(2);

    static int num(JsonObject row, String key) { return row.get(key).getAsInt(); }
    static String str(JsonObject row, String key) { return row.get(key).getAsString(); }
    static LocalDateTime time(String text) { return LocalDateTime.parse(text.replace(' ', 'T')); }
    private List<JsonObject> rows(JsonObject seed, String table) {
        return seed.getAsJsonObject(table).asMap().values().stream().map(JsonElement::getAsJsonObject).toList();
    }
    Restaurant(JsonObject seed) {
        Map<Integer, Category> categories = new HashMap<>();
        for (var r : rows(seed, "menu_categories")) {
            var c = new Category(num(r,"category_id"), str(r,"name"));
            categories.put(c.id(), c);
        }
        for (var r : rows(seed, "menu_items")) {
            var item = new MenuItem(num(r,"item_id"), categories.get(num(r,"category_id")), str(r,"name"),
                r.get("price").getAsDouble(), num(r,"cooking_minutes"), r.get("is_available").getAsBoolean());
            menu.put(item.id(), item);
        }
        for (var r : rows(seed, "clients")) {
            var c = new Client(num(r,"client_id"), r.get("telegram_id").getAsLong(), str(r,"name"), str(r,"phone"), time(str(r,"registered_at")));
            clients.put(c.id(), c);
        }
        for (var r : rows(seed, "order_statuses")) {
            var s = new Status(num(r,"status_id"), str(r,"code"), str(r,"title"));
            statuses.put(s.id(), s);
        }
        for (var r : rows(seed, "couriers")) {
            var c = new Courier(num(r,"courier_id"), str(r,"name"), str(r,"phone"), r.get("is_free").getAsBoolean());
            couriers.put(c.id(), c);
        }
        Map<Integer, List<OrderLine>> lines = new HashMap<>();
        for (var value : seed.getAsJsonArray("order_lines")) {
            var r = value.getAsJsonObject();
            lines.computeIfAbsent(num(r,"order_id"), k -> new ArrayList<>()).add(
                new OrderLine(menu.get(num(r,"item_id")), num(r,"quantity"), r.get("unit_price").getAsDouble()));
        }
        for (var r : rows(seed, "orders")) {
            int id = num(r,"order_id");
            Courier courier = r.get("courier_id").isJsonNull() ? null : couriers.get(num(r,"courier_id"));
            orders.put(id, new Order(id, clients.get(num(r,"client_id")), statuses.get(num(r,"status_id")), courier,
                time(str(r,"created_at")), r.get("total_price").getAsDouble(), num(r,"estimated_minutes"), lines.getOrDefault(id,List.of())));
        }
    }
    private int nextId(Map<Integer, ?> rows) {
        return rows.keySet().stream().mapToInt(Integer::intValue).max().orElse(0) + 1;
    }
    Client client(long telegramId) {
        return clients.values().stream().filter(c -> c.telegramId() == telegramId).findFirst().orElse(null);
    }
    Client register(long telegramId, String name, String phone, LocalDateTime now) {
        List<String> errors = new ArrayList<>();
        name = name.strip();
        if (name.isEmpty()) errors.add("имя не может быть пустым");
        if (name.codePointCount(0,name.length()) > 50) errors.add("имя длиннее 50 символов");
        long digits = phone.codePoints().filter(Character::isDigit).count();
        if (digits < 10 || digits > 15) errors.add("в телефоне должно быть от 10 до 15 цифр");
        if (!errors.isEmpty()) throw new IllegalArgumentException(String.join("\n", errors));
        Client old = client(telegramId);
        Client c = new Client(old == null ? nextId(clients) : old.id(), telegramId, name, phone.strip(), old == null ? now : old.registeredAt());
        clients.put(c.id(), c);
        return c;
    }
    List<OrderLine> validate(JsonArray raw) {
        Map<MenuItem,Integer> quantities = new LinkedHashMap<>();
        List<String> errors = new ArrayList<>();
        for (var value : raw) {
            var row = value.getAsJsonObject();
            int id = num(row,"item_id");
            MenuItem item = menu.get(id);
            if (item == null) errors.add("позиции №" + id + " нет в меню");
            else if (!item.available()) errors.add("позиция «" + item.name() + "» сейчас недоступна");
            else {
                var quantity = row.get("quantity");
                if (quantity == null || !quantity.isJsonPrimitive() || !quantity.getAsJsonPrimitive().isNumber()
                        || !quantity.getAsString().matches("[1-9][0-9]?") || quantity.getAsInt() > 20)
                    errors.add("количество «" + item.name() + "» должно быть целым от 1 до 20");
                else quantities.merge(item, quantity.getAsInt(), Integer::sum);
            }
        }
        if (raw.isEmpty()) errors.add("заказ пуст");
        if (!errors.isEmpty()) throw new IllegalArgumentException(String.join("\n", errors));
        return quantities.entrySet().stream().map(e -> new OrderLine(e.getKey(), e.getValue(), e.getKey().price())).toList();
    }
    Map.Entry<Order,Quote> create(long telegramId, JsonArray raw, LocalDateTime now) {
        Client c = client(telegramId);
        if (c == null) throw new IllegalArgumentException("клиент не зарегистрирован — сначала нужна регистрация");
        var lines = validate(raw);
        var quote = pricing.calculate(lines, c, orders.values());
        int estimate = kitchen.readyMinutes(orders.values(), lines) + 15;
        var o = new Order(nextId(orders), c, statuses.get(1), null, now, quote.total(), estimate, lines);
        orders.put(o.id(), o);
        return Map.entry(o, quote);
    }
    Order order(int id) {
        if (!orders.containsKey(id)) throw new IllegalArgumentException("заказа №" + id + " нет");
        return orders.get(id);
    }
    Status status(String code) {
        return statuses.values().stream().filter(s -> s.code().equals(code)).findFirst().orElseThrow(
            () -> new IllegalArgumentException("неизвестный статус «" + code + "»"));
    }
    Courier assign(int id) { return order(id).assign(couriers.values()); }
    Collection<Order> orders() { return Collections.unmodifiableCollection(orders.values()); }
    String clientName(Order o) { return clients.get(o.client().id()).name(); }
}