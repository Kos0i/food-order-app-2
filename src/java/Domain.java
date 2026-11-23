import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

record Client(int id, long telegramId, String name, String phone, LocalDateTime registeredAt) {}
record Category(int id, String name) {}
record MenuItem(int id, Category category, String name, double price, int minutes, boolean available) {}
record Status(int id, String code, String title) {}
record OrderLine(MenuItem item, int quantity, double unitPrice) {
    double amount() { return unitPrice * quantity; }
}

class Courier {
    private final int id;
    private final String name;
    private final String phone;
    private boolean free;

    Courier(int id, String name, String phone, boolean free) {
        this.id = id;
        this.name = name;
        this.phone = phone;
        this.free = free;
    }
    int id() { return id; }
    String name() { return name; }
    boolean free() { return free; }
    void setFree(boolean value) { free = value; }
}

class Order {
    private final int id;
    private final Client client;
    private Status status;
    private Courier courier;
    private final LocalDateTime created;
    private final double total;
    private final int estimate;
    private final List<OrderLine> lines;

    Order(int id, Client client, Status status, Courier courier, LocalDateTime created,
          double total, int estimate, List<OrderLine> lines) {
        this.id = id;
        this.client = client;
        this.status = status;
        this.courier = courier;
        this.created = created;
        this.total = total;
        this.estimate = estimate;
        this.lines = List.copyOf(lines);
    }
    int id() { return id; }
    Client client() { return client; }
    Status status() { return status; }
    Courier courier() { return courier; }
    double total() { return total; }
    int estimate() { return estimate; }
    List<OrderLine> lines() { return lines; }

    long remaining(LocalDateTime now) {
        if (status.id() >= 5) return 0;
        return Math.max(0, estimate - Duration.between(created, now).toMinutes());
    }
    Courier assign(Collection<Courier> couriers) {
        if (status.id() != 3) throw new IllegalArgumentException("курьера назначают заказу в статусе «Готовится»");
        if (courier != null) throw new IllegalArgumentException("курьер уже назначен");
        for (Courier candidate : couriers) {
            if (candidate.free()) {
                courier = candidate;
                courier.setFree(false);
                return courier;
            }
        }
        throw new IllegalArgumentException("нет свободных курьеров");
    }
    void transition(Status next) {
        int from = status.id(), to = next.id();
        boolean allowed = (from <= 4 && to == from + 1) || (from <= 2 && to == 6);
        if (!allowed) throw new IllegalArgumentException("переход «" + status.title() + "» → «" + next.title() + "» недопустим");
        if (to == 4 && courier == null) throw new IllegalArgumentException("нельзя передать заказ курьеру: курьер не назначен");
        status = next;
        if (to >= 5 && courier != null) courier.setFree(true);
    }
}
