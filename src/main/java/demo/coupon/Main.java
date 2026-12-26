package demo.coupon;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public final class Main {

    public static void main(String[] args) {
        System.exit(run(args, new PrintStream(System.out, true, StandardCharsets.UTF_8), new PrintStream(System.err, true, StandardCharsets.UTF_8)));
    }

    /** 退出码：0 例子全部符合预期，1 有例子不符合，2 例子读不懂或参数不对。 */
    static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length != 2) {
            err.println("用法：java -jar coupon-calc.jar 例子目录 结果.html");
            return 2;
        }
        List<Path> files;
        try (Stream<Path> s = Files.list(Path.of(args[0]))) {
            files = s.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        } catch (IOException e) {
            err.println("目录打不开：" + e);
            return 2;
        }
        if (files.isEmpty()) {
            err.println(args[0] + " 里没有 .json 例子");
            return 2;
        }
        int wrong = 0;
        List<String> cards = new ArrayList<>();
        for (Path file : files) {
            try {
                Example ex = Example.read(file);
                Calculator.Quote q = Calculator.best(ex.lines(), ex.couponList());
                boolean ok = q.payCents() == Money.cents(ex.expectPay());
                wrong += ok ? 0 : 1;
                String text = describe(ex, q);
                String verdict = ok ? "符合预期" : "不符合预期，预期实付 " + ex.expectPay();
                out.println("== " + ex.title() + "（" + verdict + "）\n" + text);
                cards.add("<section><h2>" + esc(ex.title()) + " <small class=\"" + (ok ? "ok" : "bad") + "\">" + esc(verdict)
                        + "</small></h2><p>" + esc(ex.note()) + "</p><pre>" + esc(text) + "</pre></section>");
            } catch (IOException | RuntimeException e) {
                err.println(file.getFileName() + "：" + e.getMessage());
                return 2;
            }
        }
        out.println(files.size() + " 个例子，" + (files.size() - wrong) + " 个符合预期");
        try {
            Files.writeString(Path.of(args[1]), """
                    <!DOCTYPE html><html lang="zh-CN"><head><meta charset="utf-8"><title>优惠券计算例子</title>
                    <meta name="viewport" content="width=device-width,initial-scale=1"><style>
                    body{font:15px/1.6 -apple-system,"PingFang SC","Microsoft YaHei",sans-serif;margin:24px auto;max-width:820px;padding:0 16px;color:#222}
                    h1{font-size:22px}h2{font-size:17px;margin-bottom:4px}p{margin:4px 0 8px;color:#555}
                    small{font-size:13px;font-weight:normal}.ok{color:#15803d}.bad{color:#b91c1c}
                    pre{background:#f6f7f9;padding:12px 16px;border-radius:8px;white-space:pre-wrap;font:inherit;margin:0 0 24px}
                    </style></head><body><h1>优惠券计算例子</h1>
                    """ + String.join("\n", cards) + "</body></html>\n");
        } catch (IOException e) {
            err.println("结果写不进去：" + e);
            return 2;
        }
        return wrong == 0 ? 0 : 1;
    }

    static String describe(Example ex, Calculator.Quote q) {
        StringBuilder sb = new StringBuilder();
        List<String> used = q.applied().stream().map(a -> a.coupon().id()).toList();
        sb.append("原价 ").append(Money.yuan(q.originalCents())).append("，实付 ").append(Money.yuan(q.payCents())).append('\n');
        q.applied().forEach(a -> sb.append("  用了「").append(a.coupon().id()).append("」，减 ").append(Money.yuan(a.offCents())).append('\n'));
        for (Coupon c : ex.couponList()) {
            if (!used.contains(c.id())) {
                String why = Calculator.whyNot(q.lines(), c);
                sb.append("  没用「").append(c.id()).append("」：").append(why == null ? "能用，但这样买不是最省" : why).append('\n');
            }
        }
        for (int i = 0; i < q.lines().size(); i++) {
            Line l = q.lines().get(i);
            sb.append("  ").append(l.sku()).append(" × ").append(l.qty()).append("：原价 ").append(Money.yuan(l.totalCents()))
                    .append("，分摊后实付 ").append(Money.yuan(q.paidByLine()[i])).append('\n');
        }
        int[] done = new int[q.lines().size()];
        for (Example.RefundIn r : ex.refunds() == null ? List.<Example.RefundIn>of() : ex.refunds()) {
            int i = q.lines().stream().map(Line::sku).toList().indexOf(r.sku());
            if (i < 0) {
                throw new IllegalArgumentException("要退的「" + r.sku() + "」不在购物车里");
            }
            sb.append("  退 ").append(r.qty()).append(" 件「").append(r.sku()).append("」：退 ")
                    .append(Money.yuan(q.refundCents(i, done[i], r.qty()))).append('\n');
            done[i] += r.qty();
        }
        return sb.toString();
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
