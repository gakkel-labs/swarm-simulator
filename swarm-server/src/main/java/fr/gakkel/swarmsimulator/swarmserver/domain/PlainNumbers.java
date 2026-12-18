package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.math.BigDecimal;

/** Numbers written for the operator: 7000.0 is "7000", 0.5 stays "0.5", never "1.2E7". */
final class PlainNumbers {

    private PlainNumbers() {}

    static String of(double value) {
        // BigDecimal cannot hold NaN or an infinity: those keep the Java spelling.
        if (!Double.isFinite(value)) {
            return Double.toString(value);
        }
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }
}
