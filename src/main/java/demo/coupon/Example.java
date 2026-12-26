package demo.coupon;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** examples 目录里的一个文件：一个购物车、几张券、预期实付。 */
record Example(String title, String note, List<Item> cart, List<CouponIn> coupons, List<RefundIn> refunds, String expectPay) {

    record Item(String sku, String category, String price, int qty) {
    }

    record CouponIn(String id, Coupon.Type type, String threshold, int rate, String value, String maxOff,
                    String category, boolean stackable) {
    }

    record RefundIn(String sku, int qty) {
    }

    /** 多写或写错了字段名会直接报错，不会当没看见。 */
    static Example read(Path file) throws IOException {
        return new ObjectMapper().readValue(file.toFile(), Example.class);
    }

    List<Line> lines() {
        return cart.stream().map(i -> new Line(i.sku, i.category, Money.cents(i.price), i.qty)).toList();
    }

    List<Coupon> couponList() {
        return coupons.stream().map(c -> new Coupon(c.id, c.type, orZero(c.threshold), c.rate, orZero(c.value),
                orZero(c.maxOff), c.category, c.stackable)).toList();
    }

    private static long orZero(String yuan) {
        return yuan == null ? 0 : Money.cents(yuan);
    }
}
