import java.math.*;
import java.util.*;

interface Discount {
    long amount(List<OrderLine> lines, int delivered, long balance);
}
abstract class PercentageDiscount implements Discount {
    private final int rate;
    PercentageDiscount(int rate) { this.rate = rate; }
    protected long percent(long base) {
        return BigDecimal.valueOf(base).multiply(BigDecimal.valueOf(rate))
            .movePointLeft(2).setScale(0, RoundingMode.HALF_EVEN).longValueExact();
    }
}
class VolumeDiscount extends PercentageDiscount {
    VolumeDiscount() { super(10); }
    public long amount(List<OrderLine> lines, int delivered, long balance) {
        long eligible = 0;
        for (OrderLine line : lines)
            if (line.quantity() >= 3) eligible = Math.addExact(eligible, line.amount());
        return percent(eligible);
    }
}
class LoyaltyDiscount extends PercentageDiscount {
    LoyaltyDiscount() { super(5); }
    public long amount(List<OrderLine> lines, int delivered, long balance) {
        return delivered >= 5 ? percent(balance) : 0;
    }
}
record Quote(long subtotal, List<Long> discounts, long total) {}
class Pricing {
    private final List<Discount> rules = List.of(new VolumeDiscount(), new LoyaltyDiscount());
    Quote calculate(List<OrderLine> lines, int delivered) {
        long subtotal = 0;
        for (OrderLine line : lines) subtotal = Math.addExact(subtotal, line.amount());
        List<Long> amounts = new ArrayList<>();
        long balance = subtotal;
        for (Discount rule : rules) {
            long amount = rule.amount(lines, delivered, balance);
            amounts.add(amount);
            balance -= amount;
        }
        return new Quote(subtotal, List.copyOf(amounts), balance);
    }
}
class Kitchen {
    private final int stations;
    Kitchen(int stations) {
        if (stations < 1) throw new IllegalArgumentException("нужна хотя бы одна станция");
        this.stations = stations;
    }
    int readyMinutes(Collection<List<Integer>> queue, List<OrderLine> newLines) {
        int[] loads = new int[stations];
        for (List<Integer> group : queue) schedule(group, loads);
        List<Integer> times = new ArrayList<>();
        for (OrderLine line : newLines)
            times.addAll(Collections.nCopies(line.quantity(), line.item().minutes()));
        return schedule(times, loads);
    }
    private int schedule(List<Integer> times, int[] loads) {
        times.sort(Comparator.reverseOrder());
        int ready = 0;
        for (int minutes : times) {
            int best = 0;
            for (int s = 1; s < loads.length; s++) if (loads[s] < loads[best]) best = s;
            loads[best] = Math.addExact(loads[best], minutes);
            ready = Math.max(ready, loads[best]);
        }
        return ready;
    }
}
