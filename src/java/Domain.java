import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

record Client(long id, long telegramId, String name) {}
record Category(long id, String name) {}
record MenuItem(long id, Category category, String name, long priceKop, int minutes, boolean available) {}
record Status(int id, String code, String title) {}
record OrderLine(MenuItem item, int quantity, long unitPriceKop) {
    long amount() { return Math.multiplyExact(unitPriceKop, quantity); }
}
record Courier(long id, String name) {}

record Order(long id, Status status, Long courierId, LocalDateTime created, long totalKop, int estimate) {
    long remaining(LocalDateTime now) {
        if (status.id() >= 5) return 0;
        return Math.max(0, estimate - Math.max(0, Duration.between(created, now).toMinutes()));
    }
    Courier assign(List<Courier> free) {
        if (status.id() != 3) throw new IllegalArgumentException("курьера назначают заказу в статусе «Готовится»");
        if (courierId != null) throw new IllegalArgumentException("курьер уже назначен");
        if (free.isEmpty()) throw new IllegalArgumentException("нет свободных курьеров");
        return free.getFirst();
    }
    void transition(Status next) {
        int from = status.id(), to = next.id();
        if (!((from <= 4 && to == from + 1) || (from <= 2 && to == 6)))
            throw new IllegalArgumentException("переход «" + status.title() + "» → «" + next.title() + "» недопустим");
        if (to == 4 && courierId == null)
            throw new IllegalArgumentException("нельзя передать заказ курьеру: курьер не назначен");
    }
}
