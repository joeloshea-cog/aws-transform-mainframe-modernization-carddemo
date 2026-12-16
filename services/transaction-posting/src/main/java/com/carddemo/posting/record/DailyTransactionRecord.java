package com.carddemo.posting.record;

import java.math.BigDecimal;

/** CVTRA06Y (DALYTRAN-RECORD), 350 characters. */
public record DailyTransactionRecord(
        String id,
        String typeCd,
        String catCd,
        String source,
        String description,
        BigDecimal amount,
        String merchantId,
        String merchantName,
        String merchantCity,
        String merchantZip,
        String cardNum,
        String origTs,
        String procTs,
        String filler) {

    public static final int LENGTH = 350;

    public static DailyTransactionRecord parse(String line) {
        FieldReader in = new FieldReader(line, LENGTH, "DALYTRAN-RECORD");
        return new DailyTransactionRecord(
                in.text(16),
                in.text(2),
                in.text(4),
                in.text(10),
                in.text(100),
                in.zoned(11, 2),
                in.text(9),
                in.text(50),
                in.text(50),
                in.text(10),
                in.text(16),
                in.text(26),
                in.text(26),
                in.text(20));
    }

    public String format() {
        return new FieldWriter(LENGTH)
                .text(id, 16)
                .text(typeCd, 2)
                .text(catCd, 4)
                .text(source, 10)
                .text(description, 100)
                .zoned(amount, 11, 2)
                .text(merchantId, 9)
                .text(merchantName, 50)
                .text(merchantCity, 50)
                .text(merchantZip, 10)
                .text(cardNum, 16)
                .text(origTs, 26)
                .text(procTs, 26)
                .text(filler, 20)
                .toString();
    }

    /** The same fields as a transaction master record, with the given processing timestamp. */
    public TransactionRecord toTransaction(String processingTs) {
        return new TransactionRecord(id, typeCd, catCd, source, description, amount, merchantId,
                merchantName, merchantCity, merchantZip, cardNum, origTs, processingTs, filler);
    }
}
