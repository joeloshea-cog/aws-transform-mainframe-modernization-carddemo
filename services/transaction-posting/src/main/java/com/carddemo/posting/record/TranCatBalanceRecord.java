package com.carddemo.posting.record;

import java.math.BigDecimal;

/** CVTRA01Y (TRAN-CAT-BAL-RECORD), 50 characters. Key: account, type, category. */
public record TranCatBalanceRecord(String acctId, String typeCd, String catCd, BigDecimal balance, String filler) {

    public static final int LENGTH = 50;

    public static TranCatBalanceRecord parse(String line) {
        FieldReader in = new FieldReader(line, LENGTH, "TRAN-CAT-BAL-RECORD");
        return new TranCatBalanceRecord(in.text(11), in.text(2), in.text(4), in.zoned(11, 2), in.text(22));
    }

    public String format() {
        return new FieldWriter(LENGTH)
                .text(acctId, 11)
                .text(typeCd, 2)
                .text(catCd, 4)
                .zoned(balance, 11, 2)
                .text(filler, 22)
                .toString();
    }

    public TranCatBalanceRecord withBalance(BigDecimal balance) {
        return new TranCatBalanceRecord(acctId, typeCd, catCd, balance, filler);
    }
}
