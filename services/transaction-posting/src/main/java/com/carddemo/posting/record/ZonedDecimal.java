package com.carddemo.posting.record;

import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * Signed zoned decimal (PIC S9(n)V99, DISPLAY) with the mainframe sign in the last character:
 * '{' and 'A'-'I' are +0 to +9, '}' and 'J'-'R' are -0 to -9. {@code 0000005047G} is +504.77.
 */
public final class ZonedDecimal {

    private static final String POSITIVE = "{ABCDEFGHI";
    private static final String NEGATIVE = "}JKLMNOPQR";

    private ZonedDecimal() {
    }

    /** A plain digit as last character is read as positive. Negative zero reads as zero. */
    public static BigDecimal decode(String field, int scale) {
        if (field.isEmpty()) {
            throw new IllegalArgumentException("Empty zoned decimal");
        }
        int last = field.length() - 1;
        char signChar = field.charAt(last);
        int digit;
        boolean negative = false;
        if ((digit = POSITIVE.indexOf(signChar)) >= 0) {
            // positive
        } else if ((digit = NEGATIVE.indexOf(signChar)) >= 0) {
            negative = true;
        } else if (signChar >= '0' && signChar <= '9') {
            digit = signChar - '0';
        } else {
            throw new IllegalArgumentException("Invalid zoned decimal '" + field + "'");
        }
        for (int i = 0; i < last; i++) {
            char c = field.charAt(i);
            if (c < '0' || c > '9') {
                throw new IllegalArgumentException("Invalid zoned decimal '" + field + "'");
            }
        }
        BigInteger unscaled = new BigInteger(field.substring(0, last) + digit);
        return new BigDecimal(negative ? unscaled.negate() : unscaled, scale);
    }

    /** Always writes a sign character. Fails if the value needs more digits or decimals than the field has. */
    public static String encode(BigDecimal value, int digits, int scale) {
        BigInteger unscaled = value.setScale(scale).unscaledValue();
        String text = unscaled.abs().toString();
        if (text.length() > digits) {
            throw new IllegalArgumentException(value + " does not fit in " + digits + " digits");
        }
        text = "0".repeat(digits - text.length()) + text;
        int last = digits - 1;
        String signs = unscaled.signum() < 0 ? NEGATIVE : POSITIVE;
        return text.substring(0, last) + signs.charAt(text.charAt(last) - '0');
    }
}
