package com.carddemo.posting.record;

/** CVACT03Y (CARD-XREF-RECORD), 50 characters. */
public record CardXrefRecord(String cardNum, String custId, String acctId, String filler) {

    public static final int LENGTH = 50;

    public static CardXrefRecord parse(String line) {
        FieldReader in = new FieldReader(line, LENGTH, "CARD-XREF-RECORD");
        return new CardXrefRecord(in.text(16), in.text(9), in.text(11), in.text(14));
    }

    public String format() {
        return new FieldWriter(LENGTH)
                .text(cardNum, 16)
                .text(custId, 9)
                .text(acctId, 11)
                .text(filler, 14)
                .toString();
    }
}
