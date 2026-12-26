package demo.coupon;

/** 购物车里的一行。 */
record Line(String sku, String category, long priceCents, int qty) {

    Line {
        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException("商品没有名字");
        }
        if (qty < 1 || qty > 9999) {
            throw new IllegalArgumentException("「" + sku + "」数量要在 1 到 9999 之间，现在是 " + qty);
        }
    }

    long totalCents() {
        return priceCents * qty;
    }
}
