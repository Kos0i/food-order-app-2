import java.time.LocalDateTime;
import java.util.*;

record Created(Order order, Quote quote) {}
class Restaurant {
    private final Repository repo;
    private final Pricing pricing = new Pricing();
    private final Kitchen kitchen = new Kitchen(2);
    Restaurant(Repository repo) { this.repo = repo; }
    Client register(long telegramId, String name, String phone, String now) {
        name = name.strip();
        long digits = phone.chars().filter(c -> c >= '0' && c <= '9').count();
        List<String> errors = new ArrayList<>();
        if (telegramId <= 0) errors.add("нужен положительный Telegram ID");
        if (name.isEmpty() || name.codePointCount(0,name.length()) > 50) errors.add("имя должно содержать от 1 до 50 символов");
        if (digits < 10 || digits > 15) errors.add("в телефоне должно быть от 10 до 15 цифр");
        if (!errors.isEmpty()) throw new IllegalArgumentException(String.join(" / ", errors));
        return repo.register(telegramId,name,phone.strip(),now);
    }
    List<OrderLine> validate(List<String> specs) {
        if (specs.isEmpty()) throw new IllegalArgumentException("заказ пуст");
        Map<MenuItem,Integer> quantities = new LinkedHashMap<>();
        List<String> errors = new ArrayList<>();
        for (String spec : specs) {
            try {
                String[] pair = spec.split(":",-1);
                if (pair.length != 2 || !pair[0].matches("[0-9]+"))
                    throw new IllegalArgumentException("ожидается пара ID:количество");
                MenuItem item = repo.menuItem(Long.parseLong(pair[0]));
                if (!item.available()) throw new IllegalArgumentException("позиция «" + item.name() + "» сейчас недоступна");
                if (!pair[1].matches("[1-9][0-9]?") || Integer.parseInt(pair[1]) > 20)
                    throw new IllegalArgumentException("количество «" + item.name() + "» должно быть целым от 1 до 20");
                int sum = quantities.merge(item,Integer.parseInt(pair[1]),Integer::sum);
                if (sum > 20) throw new IllegalArgumentException("сумма порций одного блюда превышает 20");
            } catch (IllegalArgumentException ex) { errors.add(ex.getMessage()); }
        }
        if (!errors.isEmpty()) throw new IllegalArgumentException(String.join(" / ",errors));
        return quantities.entrySet().stream().map(e -> new OrderLine(e.getKey(),e.getValue(),e.getKey().priceKop())).toList();
    }
    Created create(long telegram, List<String> specs, String at) {
        Client client = repo.client(telegram);
        List<OrderLine> lines = validate(specs);
        Quote quote = pricing.calculate(lines, repo.loyaltyCount(client.id()));
        int estimate = Math.addExact(kitchen.readyMinutes(repo.kitchenQueue(),lines),15);
        long id = repo.insert(client.id(),quote.total(),estimate,at,lines);
        return new Created(repo.order(id),quote);
    }
    Courier assign(long id) {
        Courier courier = repo.order(id).assign(repo.firstFree());
        repo.assign(id,courier.id());
        return courier;
    }
    Status transition(long id, String code) {
        Order order = repo.order(id);
        Status next = repo.status(code);
        order.transition(next);
        repo.transition(id,next);
        return next;
    }
}
