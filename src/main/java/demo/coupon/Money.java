package demo.coupon;

import java.math.BigDecimal;

/** 金额一律用「分」的整数算，只在进出的时候换成元。 */
final class Money {

    static long cents(String yuan) {
        if (yuan == null || !yuan.matches("\\d{1,8}(\\.\\d{1,2})?")) {
            throw new IllegalArgumentException("金额看不懂：「" + yuan + "」（要正数，最多两位小数）");
        }
        return new BigDecimal(yuan).movePointRight(2).longValueExact();
    }

    static String yuan(long cents) {
        return String.format("%d.%02d", cents / 100, cents % 100);
    }
}
