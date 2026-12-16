package com.carddemo.posting.record;

import com.carddemo.posting.SampleData;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class SampleFileRoundTripTest {

    @Test
    void dailyTransactionsWriteBackToTheSameBytes() throws IOException {
        assertRoundTrip(SampleData.DAILY_TRANSACTIONS, 350, 300, l -> DailyTransactionRecord.parse(l).format());
    }

    @Test
    void transactionLayoutWritesBackToTheSameBytes() throws IOException {
        assertRoundTrip(SampleData.DAILY_TRANSACTIONS, 350, 300, l -> TransactionRecord.parse(l).format());
    }

    @Test
    void accountsWriteBackToTheSameBytes() throws IOException {
        assertRoundTrip(SampleData.ACCOUNTS, 300, 50, l -> AccountRecord.parse(l).format());
    }

    @Test
    void cardXrefsWriteBackToTheSameBytes() throws IOException {
        assertRoundTrip(SampleData.CARD_XREF, 50, 50, l -> CardXrefRecord.parse(l).format());
    }

    @Test
    void tranCatBalancesWriteBackToTheSameBytes() throws IOException {
        assertRoundTrip(SampleData.TRAN_CAT_BALANCES, 50, 50, l -> TranCatBalanceRecord.parse(l).format());
    }

    /** Expected bytes are built from the raw file here, without RecordFile, so the padding rule is checked too. */
    private static void assertRoundTrip(Path file, int recordLength, int expectedRecords,
                                        Function<String, String> parseAndFormat) throws IOException {
        String raw = new String(Files.readAllBytes(file), RecordFile.CHARSET);
        String[] rawLines = raw.split("\n");
        assertThat(rawLines).hasSize(expectedRecords);

        List<String> records = RecordFile.readPadded(file, recordLength);
        assertThat(records).hasSize(expectedRecords);

        for (int i = 0; i < rawLines.length; i++) {
            String expected = String.format("%-" + recordLength + "s", rawLines[i].replace("\r", ""));
            assertThat(expected).hasSize(recordLength);
            assertThat(parseAndFormat.apply(records.get(i)))
                    .as("%s record %d", file.getFileName(), i + 1)
                    .isEqualTo(expected);
        }
    }

    @Test
    void writingRecordsGivesBackTheFileWithoutCarriageReturns(@org.junit.jupiter.api.io.TempDir Path dir) throws IOException {
        Path copy = dir.resolve("tcatbal.txt");
        RecordFile.write(copy, RecordFile.readPadded(SampleData.TRAN_CAT_BALANCES, 50));
        String original = new String(Files.readAllBytes(SampleData.TRAN_CAT_BALANCES), RecordFile.CHARSET);
        assertThat(new String(Files.readAllBytes(copy), RecordFile.CHARSET)).isEqualTo(original.replace("\r", ""));
    }

    @Test
    void theFiftyNegativeAmountsInDailyTransactionsReadAsNegative() {
        List<String> lines = RecordFile.readLines(SampleData.DAILY_TRANSACTIONS);
        int negativeSigns = 0;
        int negativeAmounts = 0;
        for (String line : lines) {
            char sign = line.charAt(142);
            BigDecimal amount = DailyTransactionRecord.parse(line).amount();
            if ("}JKLMNOPQR".indexOf(sign) >= 0) {
                negativeSigns++;
                assertThat(amount).as(line.substring(132, 143)).isNegative();
            } else {
                assertThat(amount).as(line.substring(132, 143)).isNotNegative();
            }
            if (amount.signum() < 0) {
                negativeAmounts++;
            }
        }
        assertThat(negativeSigns).isEqualTo(50);
        assertThat(negativeAmounts).isEqualTo(50);
    }

    @Test
    void firstDailyTransactionFields() {
        DailyTransactionRecord first = DailyTransactionRecord.parse(
                RecordFile.readLines(SampleData.DAILY_TRANSACTIONS).get(0));
        assertThat(first.id()).isEqualTo("0000000000683580");
        assertThat(first.typeCd()).isEqualTo("01");
        assertThat(first.catCd()).isEqualTo("0001");
        assertThat(first.source()).isEqualTo("POS TERM");
        assertThat(first.description()).isEqualTo("Purchase at Abshire-Lowe");
        assertThat(first.amount()).isEqualTo(new BigDecimal("504.77"));
        assertThat(first.merchantId()).isEqualTo("800000000");
        assertThat(first.merchantName()).isEqualTo("Abshire-Lowe");
        assertThat(first.merchantCity()).isEqualTo("North Enoshaven");
        assertThat(first.merchantZip()).isEqualTo("72112");
        assertThat(first.cardNum()).isEqualTo("4859452612877065");
        assertThat(first.origTs()).isEqualTo("2022-06-10 19:27:53.000000");
        assertThat(first.procTs()).isEmpty();
        assertThat(first.filler()).isEmpty();

        TransactionRecord posted = first.toTransaction("2026-01-02-03.04.05.060000");
        assertThat(posted.procTs()).isEqualTo("2026-01-02-03.04.05.060000");
        assertThat(posted.format().substring(0, 304)).isEqualTo(first.format().substring(0, 304));
        assertThat(posted.format().substring(304, 330)).isEqualTo("2026-01-02-03.04.05.060000");
    }

    @Test
    void recordsOfTheWrongLengthAreRefused() {
        assertThatIllegalArgumentException().isThrownBy(() -> DailyTransactionRecord.parse("x".repeat(349)));
        assertThatIllegalArgumentException().isThrownBy(() -> AccountRecord.parse("x".repeat(301)));
        assertThatIllegalArgumentException().isThrownBy(() -> RecordFile.readPadded(SampleData.ACCOUNTS, 299));
    }
}
