package com.carddemo.posting.record;

import java.math.BigDecimal;

/** Writes the fields of one fixed-width record from left to right. */
final class FieldWriter {

    private final StringBuilder out;

    FieldWriter(int length) {
        this.out = new StringBuilder(length);
    }

    FieldWriter text(String value, int length) {
        if (value.length() > length) {
            throw new IllegalArgumentException("'" + value + "' is longer than " + length);
        }
        out.append(value).append(" ".repeat(length - value.length()));
        return this;
    }

    FieldWriter zoned(BigDecimal value, int digits, int scale) {
        out.append(ZonedDecimal.encode(value, digits, scale));
        return this;
    }

    @Override
    public String toString() {
        return out.toString();
    }
}
