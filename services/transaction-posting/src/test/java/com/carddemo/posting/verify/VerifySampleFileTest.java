package com.carddemo.posting.verify;

import com.carddemo.posting.PostingApplication;
import com.carddemo.posting.SampleData;
import com.carddemo.posting.record.AccountRecord;
import com.carddemo.posting.record.CardXrefRecord;
import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.record.TranCatBalanceRecord;
import com.carddemo.posting.record.TransactionRecord;
import com.carddemo.posting.run.CommandDispatcher;
import com.carddemo.posting.store.AccountRepository;
import com.carddemo.posting.store.CardXrefRepository;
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
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** {@code verify} on app/data/ASCII/dailytran.txt against the loaded sample tables. */
@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
class VerifySampleFileTest {

    private static final List<String> TABLES = List.of(
            "account", "card_xref", "tran_cat_balance", "transaction", "daily_reject", "posting_run");

    @Autowired SampleDataLoader loader;
    @Autowired AccountRepository accounts;
    @Autowired CardXrefRepository cardXrefs;
    @Autowired TranCatBalanceRepository tranCatBalances;
    @Autowired TransactionRepository transactions;
    @Autowired JdbcTemplate jdbc;

    @TempDir Path dir;

    @BeforeEach
    void load() {
        loader.load(SampleData.ACCOUNTS, SampleData.CARD_XREF, SampleData.TRAN_CAT_BALANCES);
    }

    @Test
    @Tag("REQ-F-001") @Tag("REQ-F-002") @Tag("REQ-F-003") @Tag("REQ-F-006") @Tag("REQ-F-007")
    @Tag("REQ-F-009") @Tag("REQ-F-011")
    void everyTransactionIsFollowedByItsFiveMessageLines() throws Exception {
        List<String> report = verifyToFile();
        List<String> input = RecordFile.readLines(SampleData.DAILY_TRANSACTIONS);
        Map<String, CardXrefRecord> xrefByCard = new LinkedHashMap<>();
        cardXrefs.findAll().forEach(x -> xrefByCard.put(x.cardNum(), x));

        assertThat(input).hasSize(300);
        for (int i = 0; i < input.size(); i++) {
            String record = input.get(i);
            CardXrefRecord xref = xrefByCard.get(record.substring(262, 278));
            assertThat(report.subList(1 + 6 * i, 7 + 6 * i)).as("transaction %d", i + 1).containsExactly(
                    record,
                    "SUCCESSFUL READ OF XREF",
                    "CARD NUMBER: " + xref.cardNum(),
                    "ACCOUNT ID : " + xref.acctId(),
                    "CUSTOMER ID: " + xref.custId(),
                    "SUCCESSFUL READ OF ACCOUNT FILE");
            assertThat(record).hasSize(350);
        }
    }

    @Test
    @Tag("REQ-F-004")
    void theSampleReportHas1807LinesWithTheLastRecordLookedUpTwice() throws Exception {
        List<String> report = verifyToFile();

        assertThat(report).hasSize(1807);
        assertThat(report.get(0)).isEqualTo("START OF EXECUTION OF PROGRAM CBTRN01C");
        assertThat(report.get(1806)).isEqualTo("END OF EXECUTION OF PROGRAM CBTRN01C");
        assertThat(report).filteredOn("SUCCESSFUL READ OF XREF"::equals).hasSize(301);
        assertThat(report).filteredOn("SUCCESSFUL READ OF ACCOUNT FILE"::equals).hasSize(301);
        assertThat(report).filteredOn(line -> line.length() == 350).hasSize(300);
        // Lines 1796 to 1801 are record 300 and its lookup; 1802 to 1806 repeat the lookup only.
        assertThat(report.get(1795)).hasSize(350);
        assertThat(report.subList(1801, 1806)).isEqualTo(report.subList(1796, 1801));
    }

    @Test
    void withoutAnOutputFileTheReportGoesToStandardOutput(CapturedOutput output) throws Exception {
        List<String> toFile = verifyToFile();

        int exitCode = PostingApplication.run("verify", "--input=" + SampleData.DAILY_TRANSACTIONS);

        assertThat(exitCode).isZero();
        assertThat(output.getOut()).contains(String.join("\n", toFile) + "\n");
    }

    @Test
    void verifyChangesNoTable() throws Exception {
        Map<String, Long> countsBefore = rowCounts();
        List<String> exportBefore = exportOfEveryTable();

        verifyToFile();

        assertThat(rowCounts()).isEqualTo(countsBefore);
        assertThat(exportOfEveryTable()).isEqualTo(exportBefore);
        assertThat(countsBefore).containsEntry("account", 50L).containsEntry("card_xref", 50L)
                .containsEntry("tran_cat_balance", 50L);
    }

    @Test
    void missingInputOptionIsAUsageErrorAndAMissingFileAFailure() {
        assertThat(PostingApplication.run("verify")).isEqualTo(CommandDispatcher.EXIT_USAGE);
        assertThat(PostingApplication.run("verify", "--input=" + dir.resolve("no-such-file.txt"),
                "--output=" + dir.resolve("report.txt"))).isEqualTo(CommandDispatcher.EXIT_FAILURE);
    }

    /** Runs the jar's {@code verify} command the way main does and returns the report lines. */
    private List<String> verifyToFile() throws Exception {
        Path reportFile = dir.resolve("cbtrn01c.txt");
        int exitCode = PostingApplication.run("verify", "--input=" + SampleData.DAILY_TRANSACTIONS,
                "--output=" + reportFile);
        assertThat(exitCode).isZero();
        String text = Files.readString(reportFile, RecordFile.CHARSET);
        assertThat(text).endsWith("\n").doesNotContain("\r");
        return List.of(text.substring(0, text.length() - 1).split("\n", -1));
    }

    private Map<String, Long> rowCounts() {
        Map<String, Long> counts = new LinkedHashMap<>();
        TABLES.forEach(t -> counts.put(t, jdbc.queryForObject("SELECT COUNT(*) FROM " + t, Long.class)));
        return counts;
    }

    /** Every row of the four record tables in copybook format, in key order. */
    private List<String> exportOfEveryTable() {
        List<String> export = new ArrayList<>();
        accounts.findAll().stream().map(AccountRecord::format).forEach(export::add);
        cardXrefs.findAll().stream().map(CardXrefRecord::format).forEach(export::add);
        tranCatBalances.findAll().stream().map(TranCatBalanceRecord::format).forEach(export::add);
        transactions.findAll().stream().map(TransactionRecord::format).forEach(export::add);
        return export;
    }
}
