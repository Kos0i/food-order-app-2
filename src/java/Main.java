import java.io.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.*;

public class Main {
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
        .withResolverStyle(ResolverStyle.STRICT);
    static BigDecimal rub(long kop) { return BigDecimal.valueOf(kop,2); }
    static void arity(List<String> args, int count) {
        if (args.size() != count) throw new IllegalArgumentException("неверное число аргументов");
    }
    static String execute(Repository repo, String op, String at, List<String> a) {
        LocalDateTime now = LocalDateTime.parse(at,CLOCK);
        Restaurant service = new Restaurant(repo);
        Json.Builder result = Json.builder();
        switch (op) {
            case "register" -> {
                arity(a,3);
                Client c = service.register(Long.parseLong(a.get(0)),a.get(1),a.get(2),at);
                result.put("status","ok").put("client_id",c.id()).put("telegram_id",c.telegramId()).put("name",c.name());
            }
            case "create" -> {
                if (a.isEmpty()) throw new IllegalArgumentException("нужен Telegram ID");
                Created c = service.create(Long.parseLong(a.getFirst()),a.subList(1,a.size()),at);
                Order o = c.order();
                result.put("order_id",o.id()).put("status",o.status().code()).put("status_description",o.status().title())
                    .put("estimated_minutes",o.estimate()).put("subtotal",rub(c.quote().subtotal()))
                    .put("volume_discount",rub(c.quote().discounts().get(0)))
                    .put("loyalty_discount",rub(c.quote().discounts().get(1))).put("total_price",rub(o.totalKop()));
            }
            case "assign" -> {
                arity(a,1);
                Courier c = service.assign(Long.parseLong(a.getFirst()));
                result.put("courier_id",c.id()).put("name",c.name());
            }
            case "update" -> {
                arity(a,2);
                Status s = service.transition(Long.parseLong(a.getFirst()),a.get(1));
                result.put("status",s.code()).put("status_description",s.title());
            }
            case "status", "latest" -> {
                arity(a,1);
                long id = Long.parseLong(a.getFirst());
                Order o = repo.order(op.equals("status") ? id : repo.latest(id));
                result.put("order_id",o.id()).put("status",o.status().code()).put("status_description",o.status().title())
                    .put("remaining_minutes",o.remaining(now)).put("estimated_minutes",o.estimate()).put("total_price",rub(o.totalKop()));
            }
            case "menu" -> {
                arity(a,0);
                result.put("items",repo.menu().stream().map(m -> Map.of("id",Long.toString(m.id()),"name",m.name(),
                    "price",rub(m.priceKop()),"cooking_minutes",m.minutes())).toList());
            }
            default -> throw new IllegalArgumentException("неизвестная операция «" + op + "»");
        }
        return result.build();
    }
    public static void main(String[] args) {
        if (args.length < 5) { System.err.println("Запуск: python run.py --help"); System.exit(2); }
        String op = args[3];
        boolean writes = Set.of("register","create","assign","update").contains(op);
        try (Sqlite db = new Sqlite(args[0],args[1],args[2])) {
            Repository repo = new Repository(db);
            System.out.println(db.transaction(writes, () -> execute(repo,op,args[4],Arrays.asList(args).subList(5,args.length))));
        } catch (IllegalArgumentException | java.time.DateTimeException e) {
            System.out.println(Json.builder().put("error",e.getMessage()).build());
            System.exit(2);
        } catch (Exception e) {
            System.err.println(e.getMessage());
            System.out.println(Json.builder().put("error","ошибка базы данных или подключения").build());
            System.exit(3);
        }
    }
}
