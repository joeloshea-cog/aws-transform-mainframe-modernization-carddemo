package com.carddemo.posting.verify;

import com.carddemo.posting.record.AccountRecord;
import com.carddemo.posting.record.CardXrefRecord;
import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.store.AccountRepository;
import com.carddemo.posting.store.CardXrefRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The lookup rules of CBTRN01C, against fakes of the two tables. */
class VerifyReportRulesTest {

    private static final String KNOWN_CARD = "4000000000000001";
    private static final String UNKNOWN_CARD = "4999999999999999";
    private static final String ORPHAN_CARD = "4000000000000099";

    @TempDir Path dir;

    private final CardXrefRepository cardXrefs = mock(CardXrefRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final VerifyReport report = new VerifyReport(cardXrefs, accounts);

    @BeforeEach
    void tables() {
        when(cardXrefs.findByCardNum(anyString())).thenReturn(Optional.empty());
        when(cardXrefs.findByCardNum(KNOWN_CARD))
                .thenReturn(Optional.of(new CardXrefRecord(KNOWN_CARD, "000000001", "00000000001", "")));
        when(cardXrefs.findByCardNum(ORPHAN_CARD))
                .thenReturn(Optional.of(new CardXrefRecord(ORPHAN_CARD, "000000099", "00000000099", "")));
        when(accounts.findById(anyString())).thenReturn(Optional.empty());
        when(accounts.findById("00000000001")).thenReturn(Optional.of(mock(AccountRecord.class)));
    }

    @Test
    @Tag("REQ-F-002") @Tag("REQ-F-003") @Tag("REQ-F-006") @Tag("REQ-F-007") @Tag("REQ-F-009") @Tag("REQ-F-011")
    void knownCardAndAccountGivesTheRecordThenTheFiveMessageLines() {
        String record = record("0000000000000001", KNOWN_CARD);

        List<String> lines = run(record);

        assertThat(lines.subList(1, 7)).containsExactly(
                record,
                "SUCCESSFUL READ OF XREF",
                "CARD NUMBER: 4000000000000001",
                "ACCOUNT ID : 00000000001",
                "CUSTOMER ID: 000000001",
                "SUCCESSFUL READ OF ACCOUNT FILE");
        verify(accounts, times(2)).findById("00000000001");
    }

    @Test
    @Tag("REQ-F-006") @Tag("REQ-F-008") @Tag("REQ-F-012")
    void unknownCardIsReportedAndTheAccountIsNotLookedUp() {
        String record = record("0000000000000002", UNKNOWN_CARD);

        List<String> lines = run(record);

        assertThat(lines.subList(1, 4)).containsExactly(
                record,
                "INVALID CARD NUMBER FOR XREF",
                "CARD NUMBER 4999999999999999 COULD NOT BE VERIFIED. SKIPPING TRANSACTION ID-0000000000000002");
        verifyNoInteractions(accounts);
    }

    @Test
    @Tag("REQ-F-009") @Tag("REQ-F-010")
    void knownCardWithMissingAccountIsReported() {
        String record = record("0000000000000003", ORPHAN_CARD);

        List<String> lines = run(record);

        assertThat(lines.subList(1, 8)).containsExactly(
                record,
                "SUCCESSFUL READ OF XREF",
                "CARD NUMBER: 4000000000000099",
                "ACCOUNT ID : 00000000099",
                "CUSTOMER ID: 000000099",
                "INVALID ACCOUNT NUMBER FOUND",
                "ACCOUNT 00000000099 NOT FOUND");
    }

    @Test
    @Tag("REQ-F-004")
    void afterEndOfFileTheLastRecordIsLookedUpAgainWithoutBeingPrinted() {
        String first = record("0000000000000001", KNOWN_CARD);
        String last = record("0000000000000002", UNKNOWN_CARD);

        List<String> lines = run(first, last);

        String skipped = "CARD NUMBER 4999999999999999 COULD NOT BE VERIFIED. SKIPPING TRANSACTION ID-0000000000000002";
        assertThat(lines).containsExactly(
                "START OF EXECUTION OF PROGRAM CBTRN01C",
                first,
                "SUCCESSFUL READ OF XREF",
                "CARD NUMBER: 4000000000000001",
                "ACCOUNT ID : 00000000001",
                "CUSTOMER ID: 000000001",
                "SUCCESSFUL READ OF ACCOUNT FILE",
                last,
                "INVALID CARD NUMBER FOR XREF",
                skipped,
                "INVALID CARD NUMBER FOR XREF",
                skipped,
                "END OF EXECUTION OF PROGRAM CBTRN01C");
        verify(cardXrefs, times(2)).findByCardNum(UNKNOWN_CARD);
    }

    @Test
    @Tag("REQ-F-004")
    void anEmptyFileStillLooksUpTheBlankRecordOnce() {
        List<String> lines = run();

        assertThat(lines).containsExactly(
                "START OF EXECUTION OF PROGRAM CBTRN01C",
                "INVALID CARD NUMBER FOR XREF",
                "CARD NUMBER " + " ".repeat(16) + " COULD NOT BE VERIFIED. SKIPPING TRANSACTION ID-" + " ".repeat(16),
                "END OF EXECUTION OF PROGRAM CBTRN01C");
    }

    @Test
    @Tag("REQ-F-002")
    void recordsAreReportedInFileOrderWithEveryCharacterKept() {
        String padded = record("0000000000000009", KNOWN_CARD);
        String other = record("0000000000000004", ORPHAN_CARD);

        List<String> lines = run(padded, other);

        assertThat(lines.get(1)).isEqualTo(padded).hasSize(350).endsWith(" ");
        assertThat(lines.indexOf(other)).isGreaterThan(1);
    }

    @Test
    @Tag("REQ-F-005")
    void aLineThatIsNot350CharactersStopsTheReportThere() throws Exception {
        Path input = dir.resolve("dailytran.txt");
        RecordFile.write(input, List.of(record("0000000000000001", KNOWN_CARD), "short",
                record("0000000000000003", KNOWN_CARD)));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        assertThatThrownBy(() -> report.write(input, new PrintStream(bytes, true, RecordFile.CHARSET)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("record 2");

        String written = bytes.toString(RecordFile.CHARSET);
        assertThat(written).contains("0000000000000001").doesNotContain("0000000000000003")
                .doesNotContain("END OF EXECUTION");
        verify(cardXrefs, times(1)).findByCardNum(anyString());
    }

    @Test
    @Tag("REQ-F-001")
    void aMissingInputFileStopsTheReportBeforeAnyLookup() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        assertThatThrownBy(() -> report.write(dir.resolve("no-such-file.txt"),
                new PrintStream(bytes, true, RecordFile.CHARSET)))
                .isInstanceOf(UncheckedIOException.class);

        assertThat(bytes.toString(RecordFile.CHARSET)).isEqualTo(
                "START OF EXECUTION OF PROGRAM CBTRN01C\nERROR OPENING DAILY TRANSACTION FILE\n");
        verify(cardXrefs, never()).findByCardNum(anyString());
    }

    private List<String> run(String... records) {
        try {
            Path input = dir.resolve("dailytran.txt");
            RecordFile.write(input, List.of(records));
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            report.write(input, new PrintStream(bytes, true, RecordFile.CHARSET));
            String text = bytes.toString(RecordFile.CHARSET);
            assertThat(text).endsWith("\n").doesNotContain("\r");
            return List.of(text.substring(0, text.length() - 1).split("\n", -1));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    /** A 350-character daily transaction with the id in columns 1 to 16 and the card in 263 to 278. */
    private static String record(String id, String cardNum) {
        StringBuilder record = new StringBuilder(" ".repeat(350));
        record.replace(0, 16, id);
        record.replace(16, 32, "010001POS TERM  ");
        record.replace(132, 143, "0000005047G");
        record.replace(262, 278, cardNum);
        record.replace(278, 304, "2022-06-10 19:27:53.000000");
        return record.toString();
    }
}
