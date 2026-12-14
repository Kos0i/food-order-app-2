import java.time.LocalDateTime;
import java.util.*;

final class Repository {
    private final Sqlite db;
    Repository(Sqlite db) { this.db = db; }
    private static long number(String s) { return Long.parseLong(s); }
    private static int integer(String s) { return Integer.parseInt(s); }
    private static String[] first(List<String[]> rows, String error) {
        if (rows.isEmpty()) throw new IllegalArgumentException(error);
        return rows.getFirst();
    }
    Client client(long telegram) {
        String[] r = first(db.query("SELECT client_id,name FROM clients WHERE telegram_id=?", telegram),
            "клиент не зарегистрирован — сначала нужна регистрация");
        return new Client(number(r[0]), telegram, r[1]);
    }
    Client register(long telegram, String name, String phone, String at) {
        db.query("""
            INSERT INTO clients(telegram_id,name,phone,registered_at) VALUES(?,?,?,?)
            ON CONFLICT(telegram_id) DO UPDATE SET name=excluded.name, phone=excluded.phone
            """, telegram, name, phone, at);
        return client(telegram);
    }
    private static final String MENU = """
        SELECT item_id,c.category_id,c.name,m.name,price_kop,cooking_minutes,is_available
        FROM menu_items m JOIN menu_categories c USING(category_id)
        """;
    private MenuItem item(String[] r) {
        return new MenuItem(number(r[0]), new Category(number(r[1]),r[2]), r[3],
            number(r[4]), integer(r[5]), integer(r[6]) == 1);
    }
    MenuItem menuItem(long id) {
        return item(first(db.query(MENU + "WHERE item_id=?", id),"позиции №" + id + " нет в меню"));
    }
    List<MenuItem> menu() {
        return db.query(MENU + "WHERE is_available=1 ORDER BY item_id").stream().map(this::item).toList();
    }
    int loyaltyCount(long clientId) {
        return db.query("SELECT order_id FROM orders WHERE client_id=? AND status_id=5 LIMIT 5", clientId).size();
    }
    Collection<List<Integer>> kitchenQueue() {
        Map<Long,List<Integer>> queue = new LinkedHashMap<>();
        for (String[] r : db.query("""
            SELECT o.order_id,l.quantity,m.cooking_minutes FROM orders o
            JOIN order_lines l USING(order_id) JOIN menu_items m USING(item_id)
            WHERE o.status_id IN (1,2,3) ORDER BY o.created_at,o.order_id,l.item_id
            """)) {
            queue.computeIfAbsent(number(r[0]), k -> new ArrayList<>())
                .addAll(Collections.nCopies(integer(r[1]),integer(r[2])));
        }
        return queue.values();
    }
    long insert(long client, long total, int minutes, String at, List<OrderLine> lines) {
        String[] id = db.query("""
            INSERT INTO orders(client_id,status_id,total_kop,estimated_minutes,created_at)
            VALUES(?,1,?,?,?) RETURNING order_id
            """,client,total,minutes,at).getFirst();
        long order = number(id[0]);
        for (OrderLine line : lines)
            db.query("INSERT INTO order_lines(order_id,item_id,quantity,unit_price_kop) VALUES(?,?,?,?)",
                order,line.item().id(),line.quantity(),line.unitPriceKop());
        return order;
    }
    Order order(long id) {
        String[] r = first(db.query("""
            SELECT status_id,code,title,courier_id,created_at,total_kop,estimated_minutes
            FROM orders JOIN order_statuses USING(status_id) WHERE order_id=?
            """,id),"заказа №" + id + " нет");
        return new Order(id,new Status(integer(r[0]),r[1],r[2]),r[3]==null ? null : number(r[3]),
            LocalDateTime.parse(r[4].replace(' ','T')),number(r[5]),integer(r[6]));
    }
    long latest(long telegram) {
        String[] r = first(db.query("""
            SELECT order_id FROM orders JOIN clients USING(client_id)
            WHERE telegram_id=? ORDER BY created_at DESC,order_id DESC LIMIT 1
            """,telegram),"заказов нет");
        return number(r[0]);
    }
    Status status(String code) {
        String[] r = first(db.query("SELECT status_id,title FROM order_statuses WHERE code=?",code),
            "неизвестный статус «" + code + "»");
        return new Status(integer(r[0]),code,r[1]);
    }
    List<Courier> firstFree() {
        return db.query("SELECT courier_id,name FROM courier_availability WHERE is_free=1 ORDER BY courier_id LIMIT 1")
            .stream().map(r -> new Courier(number(r[0]),r[1])).toList();
    }
    void assign(long order, long courier) { db.query("UPDATE orders SET courier_id=? WHERE order_id=?",courier,order); }
    void transition(long order, Status status) { db.query("UPDATE orders SET status_id=? WHERE order_id=?",status.id(),order); }
}
