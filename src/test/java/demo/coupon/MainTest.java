package demo.coupon;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MainTest {

    @TempDir
    Path dir;
    private String out;
    private String err;

    private int run(String examples) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ByteArrayOutputStream e = new ByteArrayOutputStream();
        int code = Main.run(new String[]{examples, dir.resolve("r.html").toString()},
                new PrintStream(o, true, StandardCharsets.UTF_8), new PrintStream(e, true, StandardCharsets.UTF_8));
        out = o.toString(StandardCharsets.UTF_8);
        err = e.toString(StandardCharsets.UTF_8);
        return code;
    }

    private int one(String json) throws Exception {
        Files.writeString(dir.resolve("a.json"), json);
        return run(dir.toString());
    }

    @Test
    void 自带的例子全部符合预期() throws Exception {
        assertEquals(0, run("examples"), out + err);
        assertTrue(out.contains("6 个例子，6 个符合预期"), out);
        assertTrue(out.contains("退 1 件「袜子」：退 6.66") && out.contains("退 1 件「袜子」：退 6.67"), out);
        assertTrue(Files.readString(dir.resolve("r.html")).contains("自动挑最省的用法"));
    }

    @Test
    void 预期写错会报出来() throws Exception {
        assertEquals(1, one("""
                {"title":"<b>t</b>","cart":[{"sku":"A","price":"10","qty":1}],"coupons":[],"expectPay":"9.99"}"""));
        assertTrue(out.contains("不符合预期，预期实付 9.99"), out);
        assertFalse(Files.readString(dir.resolve("r.html")).contains("<b>"));
    }

    @Test
    void 字段名写错不会当没看见() throws Exception {
        assertEquals(2, one("""
                {"title":"t","cart":[{"sku":"A","price":"10","qty":1}],"coupons":[{"id":"c","type":"REDUCE","vaule":"5"}],"expectPay":"10"}"""));
        assertTrue(err.contains("vaule"), err);
    }

    @Test
    void 退的商品不在购物车里() throws Exception {
        assertEquals(2, one("""
                {"title":"t","cart":[{"sku":"A","price":"10","qty":1}],"coupons":[],"refunds":[{"sku":"B","qty":1}],"expectPay":"10"}"""));
        assertTrue(err.contains("「B」不在购物车里"), err);
    }
}
