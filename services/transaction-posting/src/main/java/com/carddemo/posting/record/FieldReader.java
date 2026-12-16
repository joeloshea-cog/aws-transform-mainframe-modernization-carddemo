package com.carddemo.posting.record;

import java.math.BigDecimal;

/** Reads the fields of one fixed-width record from left to right. */
final class FieldReader {

    private final String line;
    private int pos;

    FieldReader(String line, int length, String name) {
        if (line.length() != length) {
            throw new IllegalArgumentException(
                    name + " record must be " + length + " characters, got " + line.length());
        }
        this.line = line;
    }

    /** Trailing spaces are dropped; {@link FieldWriter#text} puts them back. */
    String text(int length) {
        String value = line.substring(pos, pos + length);
        pos += length;
        return value.stripTrailing();
    }

    BigDecimal zoned(int digits, int scale) {
        String value = line.substring(pos, pos + digits);
        pos += digits;
        return ZonedDecimal.decode(value, scale);
    }
}
