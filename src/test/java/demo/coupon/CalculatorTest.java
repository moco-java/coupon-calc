package demo.coupon;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class CalculatorTest {

    private static Line line(String sku, String category, long cents, int qty) {
        return new Line(sku, category, cents, qty);
    }

    private static Coupon off(int rate, long max, boolean stackable) {
        return new Coupon("折" + rate, Coupon.Type.DISCOUNT, 0, rate, 0, max, null, stackable);
    }

    private static Coupon reduce(long threshold, long value, String category, boolean stackable) {
        return new Coupon("满" + threshold + "减" + value, Coupon.Type.REDUCE, threshold, 0, value, 0, category, stackable);
    }

    private static long pay(long cents, Coupon... coupons) {
        return Calculator.best(List.of(line("A", "x", cents, 1)), List.of(coupons)).payCents();
    }

    @Test
    void 满减门槛_刚好够能用_差一分不能用() {
        assertEquals(8000, pay(10000, reduce(10000, 2000, null, false)));
        assertEquals(9999, pay(9999, reduce(10000, 2000, null, false)));
        assertEquals("还差 0.01 元", Calculator.whyNot(List.of(line("A", "x", 9999, 1)), reduce(10000, 2000, null, false)));
    }

    @Test
    void 折扣封顶_和四舍五入() {
        assertEquals(45000, pay(50000, off(80, 5000, false)));
        assertEquals(4, pay(5, off(85, 0, false)));     // 4.25 分 → 4 分
        assertEquals(9, pay(10, off(85, 0, false)));    // 8.5 分 → 9 分
    }

    @Test
    void 叠加时先打折再满减_门槛看打折后的钱() {
        assertEquals(13000, pay(20000, off(80, 0, true), reduce(15000, 3000, null, true)));
        // 180 元打 8 折只剩 144，不够 150，两张不能一起用，只能选单张里更省的
        assertEquals(14400, pay(18000, off(80, 0, true), reduce(15000, 3000, null, true)));
    }

    @Test
    void 有一张不可叠加就不能一起用() {
        assertEquals(16000, pay(20000, off(80, 0, true), reduce(15000, 3000, null, false)));
        assertEquals(16000, pay(20000, off(80, 0, false), reduce(15000, 3000, null, true)));
    }

    @Test
    void 限品类的券只看也只减那一类() {
        List<Line> cart = List.of(line("米", "食品", 6000, 1), line("巾", "日用", 9000, 1));
        assertEquals(15000, Calculator.best(cart, List.of(reduce(8000, 1500, "食品", false))).payCents());
        assertArrayEquals(new long[]{4500, 9000}, Calculator.best(cart, List.of(reduce(6000, 1500, "食品", false))).paidByLine());
        assertEquals("没有能用这张券的商品", Calculator.whyNot(cart, reduce(0, 100, "家电", false)));
    }

    @Test
    void 减得比商品还多_最多减到0() {
        assertEquals(0, pay(500, reduce(0, 1000, null, false)));
    }

    @Test
    void 省得一样多_少用一张券() {
        Calculator.Quote q = Calculator.best(List.of(line("A", "x", 1000, 1)),
                List.of(off(50, 0, true), reduce(0, 1000, null, true)));
        assertEquals(0, q.payCents());
        assertEquals(1, q.applied().size());
        // 100 元：9 折再减 10 = 80，单用 8 折也是 80。先算到的是两张的组合，也要换成单张
        q = Calculator.best(List.of(line("A", "x", 10000, 1)),
                List.of(off(90, 0, true), reduce(0, 1000, null, true), off(80, 0, false)));
        assertEquals(8000, q.payCents());
        assertEquals(List.of("折80"), q.applied().stream().map(a -> a.coupon().id()).toList());
    }

    @Test
    void 分摊的零头给零头最大的那行() {
        // 10 元摊到 1 : 2，应是 3.33 和 6.67
        Calculator.Quote q = Calculator.best(List.of(line("A", "x", 10000, 1), line("B", "x", 20000, 1)),
                List.of(reduce(0, 1000, null, false)));
        assertArrayEquals(new long[]{10000 - 333, 20000 - 667}, q.paidByLine());
    }

    @Test
    void 分次退款_加起来正好等于实付_超了不让退() {
        Calculator.Quote q = Calculator.best(List.of(line("袜子", "x", 1000, 3)), List.of(reduce(0, 1000, null, false)));
        assertEquals(2000, q.refundCents(0, 0, 1) + q.refundCents(0, 1, 1) + q.refundCents(0, 2, 1));
        assertEquals(2000, q.refundCents(0, 0, 3));
        assertThrows(IllegalArgumentException.class, () -> q.refundCents(0, 2, 2));
    }

    @Test
    void 不合理的输入会报错() {
        assertThrows(IllegalArgumentException.class, () -> Calculator.best(List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> line("A", "x", 100, 0));
        assertThrows(IllegalArgumentException.class, () -> off(100, 0, false));
        assertThrows(IllegalArgumentException.class, () -> pay(100, off(90, 0, false), off(90, 0, false)));
        assertThrows(IllegalArgumentException.class, () -> pay(1_000_000_001L));
        assertEquals(1_000_000_000L * 88 / 100, pay(1_000_000_000L, off(88, 0, false)));
    }

    /** 随机造 5000 个购物车，换一种笨办法重算一遍，两边要一样；分摊和退款一分不差。 */
    @Test
    void 和笨办法算的一致() {
        Random rnd = new Random(20261227);
        int stacked = 0;
        for (int round = 0; round < 5000; round++) {
            List<Line> cart = new ArrayList<>();
            for (int i = 0, n = 1 + rnd.nextInt(4); i < n; i++) {
                cart.add(line("S" + i, rnd.nextBoolean() ? "食品" : "日用", rnd.nextInt(5000), 1 + rnd.nextInt(4)));
            }
            List<Coupon> coupons = new ArrayList<>();
            for (int i = rnd.nextInt(5); i > 0; i--) {
                String category = rnd.nextInt(3) == 0 ? "食品" : null;
                boolean stackable = rnd.nextInt(3) > 0;
                coupons.add(rnd.nextBoolean()
                        ? new Coupon("c" + i, Coupon.Type.DISCOUNT, rnd.nextInt(6000), 50 + rnd.nextInt(50), 0, rnd.nextInt(2) * rnd.nextInt(3000), category, stackable)
                        : new Coupon("c" + i, Coupon.Type.REDUCE, rnd.nextInt(6000), 0, 1 + rnd.nextInt(4000), 0, category, stackable));
            }
            Calculator.Quote q = Calculator.best(cart, coupons);
            assertEquals(slow(cart, coupons), q.payCents());
            assertEquals(q.payCents(), Arrays.stream(q.paidByLine()).sum());
            assertEquals(q.originalCents() - q.payCents(), q.applied().stream().mapToLong(Calculator.Applied::offCents).sum());
            stacked += q.applied().size() == 2 ? 1 : 0;
            for (int i = 0; i < cart.size(); i++) {
                assertTrue(q.paidByLine()[i] >= 0);
                long back = 0;
                for (int done = 0; done < cart.get(i).qty(); done++) {
                    back += q.refundCents(i, done, 1);
                }
                assertEquals(q.paidByLine()[i], back);
            }
        }
        assertTrue(stacked > 200, "叠加的情况太少，等于没测到：" + stacked);
    }

    /** 笨办法：把所有券的子集都试一遍，只看总数，不用 Calculator 的任何结果。 */
    private static long slow(List<Line> cart, List<Coupon> coupons) {
        long total = cart.stream().mapToLong(Line::totalCents).sum();
        long best = total;
        for (int mask = 1; mask < 1 << coupons.size(); mask++) {
            List<Coupon> use = new ArrayList<>();
            for (int i = 0; i < coupons.size(); i++) {
                if ((mask >> i & 1) == 1) {
                    use.add(coupons.get(i));
                }
            }
            if (use.size() > 2 || use.size() == 2 && (use.get(0).type() == use.get(1).type() || !use.get(0).stackable() || !use.get(1).stackable())) {
                continue;
            }
            use.sort((a, b) -> a.type().compareTo(b.type()));
            long food = cart.stream().filter(l -> "食品".equals(l.category())).mapToLong(Line::totalCents).sum();
            long other = total - food;
            boolean ok = true;
            for (Coupon c : use) {
                long base = c.category() == null ? food + other : food;
                if (base == 0 || base < c.thresholdCents()) {
                    ok = false;
                    break;
                }
                long off = c.type() == Coupon.Type.REDUCE ? Math.min(base, c.valueCents())
                        : base - Math.round(base * c.rate() / 100.0);
                if (c.maxOffCents() > 0) {
                    off = Math.min(off, c.maxOffCents());
                }
                if (off == 0) {
                    ok = false;
                    break;
                }
                // 分两桶记：食品、其他。不限品类的券两桶都要扣，后面限食品的满减才知道食品还剩多少
                long fromFood = c.category() != null ? off : foodShare(cart, base, off);
                food -= fromFood;
                other -= off - fromFood;
            }
            if (ok) {
                best = Math.min(best, food + other);
            }
        }
        return best;
    }

    /** 用小数算每行该摊多少，再一分一分补给零头最大的行。只在第一张券时要准，后面只看两桶的和。 */
    private static long foodShare(List<Line> cart, long base, long off) {
        long[] share = new long[cart.size()];
        BigDecimal[] rest = new BigDecimal[cart.size()];
        long left = off;
        for (int i = 0; i < share.length; i++) {
            BigDecimal exact = BigDecimal.valueOf(off).multiply(BigDecimal.valueOf(cart.get(i).totalCents()))
                    .divide(BigDecimal.valueOf(base), 20, RoundingMode.HALF_UP);
            share[i] = exact.longValue();
            rest[i] = exact.subtract(BigDecimal.valueOf(share[i]));
            left -= share[i];
        }
        for (; left > 0; left--) {
            int max = 0;
            for (int i = 1; i < rest.length; i++) {
                max = rest[i].compareTo(rest[max]) > 0 ? i : max;
            }
            share[max]++;
            rest[max] = BigDecimal.ONE.negate();
        }
        long food = 0;
        for (int i = 0; i < share.length; i++) {
            food += "食品".equals(cart.get(i).category()) ? share[i] : 0;
        }
        return food;
    }
}
