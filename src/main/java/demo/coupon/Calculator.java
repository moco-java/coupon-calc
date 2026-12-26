package demo.coupon;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 规则（改规则只动这个类）：
 * 1. 满减券最多用一张，折扣券最多用一张；
 * 2. 标了「不可叠加」的券只能单独用；
 * 3. 两张一起用时先打折、再满减，满减的门槛看打完折的钱；
 * 4. 限品类的券，门槛和优惠都只算那一类商品；
 * 5. 自动挑实付最少的用法，一样省就少用一张券。
 */
final class Calculator {

    /** 购物车总额上限 1,000 万元。再大，分摊时两个数相乘会超出 long。 */
    private static final long MAX_TOTAL_CENTS = 1_000_000_000L;

    /** 用了一张券：一共优惠多少，每行各摊多少。 */
    record Applied(Coupon coupon, long offCents, long[] offByLine) {
    }

    /** @param paidByLine 每行实付，加起来正好等于 payCents */
    record Quote(List<Line> lines, List<Applied> applied, long originalCents, long[] paidByLine, long payCents) {

        /** 第 i 行已经退了 done 件，再退 qty 件该退多少。一行全部退完，正好退回这一行的实付。 */
        long refundCents(int i, int done, int qty) {
            int bought = lines.get(i).qty();
            if (done < 0 || qty < 1 || done + qty > bought) {
                throw new IllegalArgumentException("「" + lines.get(i).sku() + "」买了 " + bought + " 件，已退 " + done + " 件，不能再退 " + qty + " 件");
            }
            return paidByLine[i] * (done + qty) / bought - paidByLine[i] * done / bought;
        }
    }

    static Quote best(List<Line> lines, List<Coupon> coupons) {
        check(lines, coupons);
        Quote best = quote(lines, List.of());
        List<Coupon> discounts = withNone(coupons, Coupon.Type.DISCOUNT);
        List<Coupon> reduces = withNone(coupons, Coupon.Type.REDUCE);
        for (Coupon d : discounts) {
            for (Coupon r : reduces) {
                if (d != null && r != null && !(d.stackable() && r.stackable())) {
                    continue;
                }
                List<Coupon> use = new ArrayList<>();
                if (d != null) {
                    use.add(d);
                }
                if (r != null) {
                    use.add(r);
                }
                Quote q = quote(lines, use);
                if (q != null && (q.payCents < best.payCents
                        || q.payCents == best.payCents && q.applied.size() < best.applied.size())) {
                    best = q;
                }
            }
        }
        return best;
    }

    /** 按给定顺序用券。有一张用不上就返回 null。 */
    private static Quote quote(List<Line> lines, List<Coupon> use) {
        long[] paid = lines.stream().mapToLong(Line::totalCents).toArray();
        long original = Arrays.stream(paid).sum();
        List<Applied> applied = new ArrayList<>();
        for (Coupon c : use) {
            if (whyNot(lines, paid, c) != null) {
                return null;
            }
            long base = base(lines, paid, c);
            long off = off(c, base);
            long[] share = allocate(lines, paid, c, base, off);
            for (int i = 0; i < paid.length; i++) {
                paid[i] -= share[i];
            }
            applied.add(new Applied(c, off, share));
        }
        return new Quote(lines, applied, original, paid, Arrays.stream(paid).sum());
    }

    /** 这张券单独用在原价上，为什么用不了；能用返回 null。 */
    static String whyNot(List<Line> lines, Coupon c) {
        return whyNot(lines, lines.stream().mapToLong(Line::totalCents).toArray(), c);
    }

    private static String whyNot(List<Line> lines, long[] paid, Coupon c) {
        long base = base(lines, paid, c);
        if (base == 0) {
            return "没有能用这张券的商品";
        }
        if (base < c.thresholdCents()) {
            return "还差 " + Money.yuan(c.thresholdCents() - base) + " 元";
        }
        return off(c, base) == 0 ? "金额太小，优惠不到 1 分钱" : null;
    }

    private static long base(List<Line> lines, long[] paid, Coupon c) {
        long base = 0;
        for (int i = 0; i < paid.length; i++) {
            base += c.covers(lines.get(i)) ? paid[i] : 0;
        }
        return base;
    }

    private static long off(Coupon c, long base) {
        if (c.type() == Coupon.Type.REDUCE) {
            return Math.min(c.valueCents(), base);
        }
        long off = base - (base * c.rate() + 50) / 100;   // 折后价四舍五入到分
        return c.maxOffCents() > 0 ? Math.min(off, c.maxOffCents()) : off;
    }

    /** 按每行金额的比例分摊，先舍去零头，剩下的几分钱给零头最大的几行。合计一分不差，也不会把哪行减成负数。 */
    private static long[] allocate(List<Line> lines, long[] paid, Coupon c, long base, long off) {
        long[] share = new long[paid.length];
        long left = off;
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < paid.length; i++) {
            if (c.covers(lines.get(i))) {
                share[i] = off * paid[i] / base;
                left -= share[i];
                order.add(i);
            }
        }
        order.sort((a, b) -> Long.compare(off * paid[b] % base, off * paid[a] % base));
        for (int k = 0; k < left; k++) {
            share[order.get(k)]++;
        }
        return share;
    }

    private static List<Coupon> withNone(List<Coupon> coupons, Coupon.Type type) {
        List<Coupon> list = new ArrayList<>();
        list.add(null);
        coupons.stream().filter(c -> c.type() == type).forEach(list::add);
        return list;
    }

    private static void check(List<Line> lines, List<Coupon> coupons) {
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("购物车是空的");
        }
        Set<String> names = new HashSet<>();
        long total = 0;
        for (Line l : lines) {
            if (!names.add(l.sku())) {
                throw new IllegalArgumentException("「" + l.sku() + "」出现了两行，先合并成一行");
            }
            total += l.totalCents();
        }
        if (total > MAX_TOTAL_CENTS) {
            throw new IllegalArgumentException("总额超过 1,000 万元，不支持");
        }
        names.clear();
        for (Coupon c : coupons) {
            if (!names.add(c.id())) {
                throw new IllegalArgumentException("券「" + c.id() + "」重复了");
            }
        }
    }
}
