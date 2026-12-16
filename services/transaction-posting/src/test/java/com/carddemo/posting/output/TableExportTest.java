package com.carddemo.posting.output;

import com.carddemo.posting.PostingApplication;
import com.carddemo.posting.SampleData;
import com.carddemo.posting.output.TableExporter.Table;
import com.carddemo.posting.record.AccountRecord;
import com.carddemo.posting.record.DailyTransactionRecord;
import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.record.TranCatBalanceRecord;
import com.carddemo.posting.record.TransactionRecord;
import com.carddemo.posting.run.CommandDispatcher;
import com.carddemo.posting.store.AccountRepository;
import com.carddemo.posting.store.SampleDataLoader;
import com.carddemo.posting.store.TranCatBalanceRepository;
import com.carddemo.posting.store.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/** S5 check 3: the table exports in copybook format, sorted by key. */
@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
@Tag("REQ-F-020")
@Tag("REQ-F-037")
class TableExportTest {

    private static final String PROC_TS = "2026-01-02-03.04.05.060000";

    @Autowired TableExporter exporter;
    @Autowired SampleDataLoader loader;
    @Autowired AccountRepository accounts;
    @Autowired TranCatBalanceRepository tranCatBalances;
    @Autowired TransactionRepository transactions;
    @TempDir Path dir;

    @BeforeEach
    void loadTheSampleFiles() {
        loader.load(SampleData.ACCOUNTS, SampleData.CARD_XREF, SampleData.TRAN_CAT_BALANCES);
        transactions.deleteAll();
    }

    @Test
    void exportingAccountsStraightAfterLoadingReproducesThePaddedInputFile() throws IOException {
        Path out = dir.resolve("acctdata.txt");

        assertThat(exporter.export(Table.ACCOUNTS, out)).isEqualTo(50);

        assertThat(Files.readAllBytes(out)).hasSize(50 * 301)
                .isEqualTo(padded(SampleData.ACCOUNTS, AccountRecord.LENGTH));
    }

    @Test
    void exportingCategoryBalancesStraightAfterLoadingReproducesThePaddedInputFile() throws IOException {
        Path out = dir.resolve("tcatbal.txt");

        assertThat(exporter.export(Table.TCATBAL, out)).isEqualTo(50);

        assertThat(Files.readAllBytes(out)).hasSize(50 * 51)
                .isEqualTo(padded(SampleData.TRAN_CAT_BALANCES, TranCatBalanceRecord.LENGTH));
    }

    @Test
    void exportingTransactionsStraightAfterLoadingGivesAnEmptyFile() throws IOException {
        Path out = dir.resolve("transact.txt");

        assertThat(exporter.export(Table.TRANSACTIONS, out)).isZero();

        assertThat(Files.size(out)).isZero();
    }

    @Test
    void transactionsAreExportedInCopybookFormatSortedByIdWhateverTheInsertOrder() throws IOException {
        List<String> daily = RecordFile.readLines(SampleData.DAILY_TRANSACTIONS);
        List<String> shuffled = new ArrayList<>(daily);
        Collections.shuffle(shuffled, new Random(37));
        shuffled.forEach(line -> transactions.insert(DailyTransactionRecord.parse(line).toTransaction(PROC_TS)));
        Path out = dir.resolve("transact.txt");

        assertThat(exporter.export(Table.TRANSACTIONS, out)).isEqualTo(300);

        // CVTRA05Y is the daily layout with the processing timestamp at 305 to 330.
        List<String> expected = daily.stream()
                .map(line -> line.substring(0, 304) + PROC_TS + line.substring(330))
                .sorted()
                .toList();
        assertThat(Files.readAllBytes(out)).hasSize(300 * 351);
        assertThat(RecordFile.readLines(out)).isEqualTo(expected);
        assertThat(RecordFile.readLines(out)).allSatisfy(line ->
                assertThat(TransactionRecord.parse(line).format()).isEqualTo(line));
    }

    @Test
    void accountsAndCategoryBalancesStaySortedByKeyAfterChangesAndInsertsOutOfOrder() {
        AccountRecord first = accounts.findById("00000000001").orElseThrow();
        accounts.update(first.withBalances(new BigDecimal("-12.34"), new BigDecimal("5.00"), new BigDecimal("-17.34")));
        accounts.insert(AccountRecord.parse("00000000000" + first.format().substring(11)));
        TranCatBalanceRecord balance = tranCatBalances.findAll().get(10);
        tranCatBalances.insert(new TranCatBalanceRecord(balance.acctId(), "02", "0005", new BigDecimal("-0.01"), ""));
        tranCatBalances.insert(new TranCatBalanceRecord(balance.acctId(), "01", "0000", new BigDecimal("7.00"), ""));

        List<String> accountRecords = exporter.records(Table.ACCOUNTS);
        List<String> balanceRecords = exporter.records(Table.TCATBAL);

        assertThat(accountRecords).hasSize(51).allMatch(r -> r.length() == 300);
        assertThat(accountRecords).extracting(r -> r.substring(0, 11)).isSorted().doesNotHaveDuplicates();
        assertThat(accountRecords.get(0)).startsWith("00000000000");
        // Balance -12.34, cycle credit 5.00 and cycle debit -17.34 as signed zoned decimals.
        assertThat(accountRecords.get(1).substring(11, 24)).isEqualTo("Y00000000123M");
        assertThat(accountRecords.get(1).substring(78, 102)).isEqualTo("00000000050{00000000173M");
        assertThat(balanceRecords).hasSize(52).allMatch(r -> r.length() == 50);
        assertThat(balanceRecords).extracting(r -> r.substring(0, 17)).isSorted().doesNotHaveDuplicates();
        assertThat(balanceRecords).contains(
                balance.acctId() + "0100000000000070{" + " ".repeat(22),
                balance.acctId() + "0200050000000000J" + " ".repeat(22));
    }

    @Test
    void theExportCommandWritesEachTable(CapturedOutput output) throws IOException {
        Path acct = dir.resolve("a.txt");
        Path tcat = dir.resolve("t.txt");
        Path tran = dir.resolve("x.txt");

        assertThat(PostingApplication.run("export", "accounts", "--output=" + acct)).isZero();
        assertThat(PostingApplication.run("export", "tcatbal", "--output=" + tcat)).isZero();
        assertThat(PostingApplication.run("export", "transactions", "--output=" + tran)).isZero();

        assertThat(Files.readAllBytes(acct)).isEqualTo(padded(SampleData.ACCOUNTS, AccountRecord.LENGTH));
        assertThat(Files.readAllBytes(tcat)).isEqualTo(padded(SampleData.TRAN_CAT_BALANCES, TranCatBalanceRecord.LENGTH));
        assertThat(Files.size(tran)).isZero();
        assertThat(output.getOut()).contains("EXPORTED accounts:50", "EXPORTED tcatbal:50", "EXPORTED transactions:0");
    }

    @Test
    void theExportCommandRefusesAnUnknownTableOrAMissingOutput() {
        assertThat(PostingApplication.run("export", "cardxref", "--output=" + dir.resolve("x.txt")))
                .isEqualTo(CommandDispatcher.EXIT_USAGE);
        assertThat(PostingApplication.run("export", "accounts")).isEqualTo(CommandDispatcher.EXIT_USAGE);
        assertThat(PostingApplication.run("export", "--output=" + dir.resolve("x.txt")))
                .isEqualTo(CommandDispatcher.EXIT_USAGE);
        assertThat(PostingApplication.run("export", "accounts", "--output=" + dir.resolve("no-such-dir/x.txt")))
                .isEqualTo(CommandDispatcher.EXIT_FAILURE);
    }

    /** The input file as the loader reads it: carriage returns dropped, padded, one record per line. */
    private static byte[] padded(Path file, int length) {
        return (String.join("\n", RecordFile.readPadded(file, length)) + "\n").getBytes(RecordFile.CHARSET);
    }
}
