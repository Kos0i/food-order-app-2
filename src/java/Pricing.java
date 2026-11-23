import java.util.*;
import java.math.*;

interface Discount {
    double amount(List<OrderLine> lines, int delivered, double balance);
}

abstract class PercentageDiscount implements Discount {
    private final double rate;
    PercentageDiscount(double rate) { this.rate = rate; }
    protected double percent(double base) { return base * rate; }
}

class VolumeDiscount extends PercentageDiscount {
    VolumeDiscount() { super(0.10); }
    public double amount(List<OrderLine> lines, int delivered, double balance) {
        double discount = 0;
        for (OrderLine line : lines) {
            if (line.quantity() >= 3) discount += percent(line.amount());
        }
        return discount;
    }
}

class LoyaltyDiscount extends PercentageDiscount {
    LoyaltyDiscount() { super(0.05); }
    public double amount(List<OrderLine> lines, int delivered, double balance) {
        return delivered >= 5 ? percent(balance) : 0;
    }
}

record Quote(double subtotal, List<Double> discounts, double total) {}

class Pricing {
    private final List<Discount> rules = List.of(new VolumeDiscount(), new LoyaltyDiscount());
    private double money(double value) {
        return new BigDecimal(value).setScale(2, RoundingMode.HALF_EVEN).doubleValue();
    }
    Quote calculate(List<OrderLine> lines, Client client, Collection<Order> orders) {
        double subtotal = 0;
        for (OrderLine line : lines) subtotal += line.amount();
        int delivered = 0;
        for (Order order : orders) {
            if (order.client().id() == client.id() && order.status().id() == 5) delivered++;
        }
        double balance = subtotal;
        List<Double> discounts = new ArrayList<>();
        for (Discount rule : rules) {
            double amount = rule.amount(lines, delivered, balance);
            discounts.add(money(amount));
            balance -= amount;
        }
        return new Quote(money(subtotal), List.copyOf(discounts), money(balance));
    }
}

class Kitchen {
    private final int stations;
    Kitchen(int stations) { this.stations = stations; }
    int readyMinutes(Collection<Order> orders, List<OrderLine> newLines) {
        int[] loads = new int[stations];
        for (Order order : orders) {
            if (order.status().id() <= 3) schedule(order.lines(), loads);
        }
        return schedule(newLines, loads);
    }
    private int schedule(List<OrderLine> lines, int[] loads) {
        List<Integer> times = new ArrayList<>();
        for (OrderLine line : lines) times.addAll(Collections.nCopies(line.quantity(), line.item().minutes()));
        times.sort(Comparator.reverseOrder());
        int ready = 0;
        for (int minutes : times) {
            int best = 0;
            for (int s = 1; s < loads.length; s++) {
                if (loads[s] < loads[best]) best = s;
            }
            loads[best] += minutes;
            ready = Math.max(ready, loads[best]);
        }
        return ready;
    }
}