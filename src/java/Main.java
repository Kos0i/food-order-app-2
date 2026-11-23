import com.google.gson.*;
import java.nio.file.*;
import java.util.Locale;

public class Main {
    private static void step(Restaurant restaurant, JsonObject row) {
        String op = Restaurant.str(row,"op"), at = Restaurant.str(row,"at");
        var now = Restaurant.time(at);
        int id = row.has("order_id") ? Restaurant.num(row,"order_id") : 0;
        long telegram = row.has("telegram_id") ? row.get("telegram_id").getAsLong() : 0;
        switch (op) {
            case "register_client" -> {
                System.out.printf("Зарегистрировать клиента (telegram_id=%d)%n", telegram);
                boolean exists = restaurant.client(telegram) != null;
                var c = restaurant.register(telegram, Restaurant.str(row,"name"), Restaurant.str(row,"phone"), now);
                System.out.printf("  OK: клиент №%d «%s» %s%n", c.id(), c.name(), exists ? "обновлён" : "создан");
            }
            case "create_order" -> {
                System.out.printf("Оформить заказ (telegram_id=%d)%n",telegram);
                var result = restaurant.create(telegram, row.getAsJsonArray("lines"), now);
                Order o = result.getKey();
                Quote q = result.getValue();
                System.out.printf("  OK: заказ №%d, статус «%s»%n",o.id(),o.status().title());
                System.out.printf("  Сумма: %.2f − скидка за количество %.2f − скидка постоянного клиента %.2f = %.2f ₽%n",
                    q.subtotal(), q.discounts().get(0), q.discounts().get(1), q.total());
                System.out.printf("  Ориентировочное время доставки: %d мин.%n",o.estimate());
            }
            case "assign_courier" -> {
                System.out.printf("Назначить курьера (заказ №%d)%n",id);
                System.out.printf("  OK: курьер «%s»%n", restaurant.assign(id).name());
            }
            case "update_status" -> {
                String code = Restaurant.str(row,"status");
                System.out.printf("Обновить статус заказа №%d -> %s%n",id,code);
                Order o = restaurant.order(id);
                Status old = o.status();
                o.transition(restaurant.status(code));
                System.out.printf("  OK: «%s» → «%s»%n",old.title(),o.status().title());
            }
            case "get_status" -> {
                System.out.printf("Сообщить статус заказа клиенту (заказ №%d, %s)%n",id,at);
                Order o = restaurant.order(id);
                System.out.printf("  Статус: «%s», осталось примерно %d мин., сумма %.2f ₽%n",o.status().title(),o.remaining(now),o.total());
            }
            default -> System.out.printf("неизвестная операция «%s»%n",op);
        }
    }
    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.ROOT);
        Path seed = Path.of(args.length > 0 ? args[0] : "data/seed.json");
        Path scenario = Path.of(args.length > 1 ? args[1] : "data/scenario.json");
        Restaurant restaurant = new Restaurant(JsonParser.parseString(Files.readString(seed)).getAsJsonObject());
        int index = 0;
        for (var row : JsonParser.parseString(Files.readString(scenario)).getAsJsonArray()) {
            System.out.printf("[%d] ",++index);
            try {
                step(restaurant,row.getAsJsonObject());
            } catch (IllegalArgumentException e) {
                for (String message : e.getMessage().split("\n")) System.out.println("  ОШИБКА: " + message);
            }
            System.out.println();
        }
        System.out.println("Итоговое состояние заказов:");
        for (Order o : restaurant.orders()) {
            System.out.printf("  №%d: %s, «%s», %.2f ₽, курьер: %s%n",o.id(),restaurant.clientName(o),
                o.status().title(),o.total(),o.courier() == null ? "—" : o.courier().id());
        }
    }
}