package demo.coupon;

/**
 * 一张券。
 *
 * @param thresholdCents 门槛，0 表示没有门槛
 * @param rate           折扣券用：88 表示 8.8 折
 * @param valueCents     满减券用：减多少
 * @param maxOffCents    折扣券用：最多优惠多少，0 表示不封顶
 * @param category       只能用在哪类商品上，null 表示都能用
 * @param stackable      能不能和另一种券一起用
 */
record Coupon(String id, Type type, long thresholdCents, int rate, long valueCents, long maxOffCents,
              String category, boolean stackable) {

    enum Type {DISCOUNT, REDUCE}

    Coupon {
        if (id == null || id.isBlank() || type == null) {
            throw new IllegalArgumentException("券要有名字和类型");
        }
        if (type == Type.DISCOUNT && (rate < 1 || rate > 99)) {
            throw new IllegalArgumentException("「" + id + "」折扣要在 1 到 99 之间（88 = 8.8 折），现在是 " + rate);
        }
        if (type == Type.REDUCE && valueCents <= 0) {
            throw new IllegalArgumentException("「" + id + "」没写减多少");
        }
    }

    boolean covers(Line line) {
        return category == null || category.equals(line.category());
    }
}
