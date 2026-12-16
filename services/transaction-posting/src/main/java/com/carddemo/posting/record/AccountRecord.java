package com.carddemo.posting.record;

import java.math.BigDecimal;

/** CVACT01Y (ACCOUNT-RECORD), 300 characters. */
public record AccountRecord(
        String id,
        String activeStatus,
        BigDecimal currBal,
        BigDecimal creditLimit,
        BigDecimal cashCreditLimit,
        String openDate,
        String expirationDate,
        String reissueDate,
        BigDecimal currCycCredit,
        BigDecimal currCycDebit,
        String addrZip,
        String groupId,
        String filler) {

    public static final int LENGTH = 300;

    public static AccountRecord parse(String line) {
        FieldReader in = new FieldReader(line, LENGTH, "ACCOUNT-RECORD");
        return new AccountRecord(
                in.text(11),
                in.text(1),
                in.zoned(12, 2),
                in.zoned(12, 2),
                in.zoned(12, 2),
                in.text(10),
                in.text(10),
                in.text(10),
                in.zoned(12, 2),
                in.zoned(12, 2),
                in.text(10),
                in.text(10),
                in.text(178));
    }

    public String format() {
        return new FieldWriter(LENGTH)
                .text(id, 11)
                .text(activeStatus, 1)
                .zoned(currBal, 12, 2)
                .zoned(creditLimit, 12, 2)
                .zoned(cashCreditLimit, 12, 2)
                .text(openDate, 10)
                .text(expirationDate, 10)
                .text(reissueDate, 10)
                .zoned(currCycCredit, 12, 2)
                .zoned(currCycDebit, 12, 2)
                .text(addrZip, 10)
                .text(groupId, 10)
                .text(filler, 178)
                .toString();
    }

    /** A copy with new balance and cycle totals; every other field unchanged. */
    public AccountRecord withBalances(BigDecimal currBal, BigDecimal currCycCredit, BigDecimal currCycDebit) {
        return new AccountRecord(id, activeStatus, currBal, creditLimit, cashCreditLimit, openDate,
                expirationDate, reissueDate, currCycCredit, currCycDebit, addrZip, groupId, filler);
    }
}
