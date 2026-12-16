package com.carddemo.posting.parity;

import com.carddemo.posting.PostingApplication;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The parity gate: runs the jar's commands (load, post, export, verify) on the inputs the COBOL was
 * run on and compares every output, byte for byte, with the committed COBOL output in
 * parity/expected. Each dataset gets its own empty database, as the COBOL run starts with an empty
 * transaction file.
 */
@ExtendWith(OutputCaptureExtension.class)
@Tag("parity")
class ParityTest {

    private static final Path REPO = Path.of(System.getProperty("carddemo.repoDir", "../.."));
    private static final Path EXPECTED = REPO.resolve("parity/expected");
    private static final Pattern PROCESSING_TIMESTAMP =
            Pattern.compile("\\d{4}-\\d\\d-\\d\\d-\\d\\d\\.\\d\\d\\.\\d\\d\\.\\d\\d0000");

    @TempDir Path out;

    @ParameterizedTest(name = "post on {0}: {2} processed, {3} rejected, equal to CBTRN02C")
    @CsvSource({
            "sample, app/data/ASCII,    300, 38, 262, 50",
            "edge,   parity/data/edge,   23, 12,  11,  2",
    })
    @Tag("REQ-F-013") @Tag("REQ-F-014") @Tag("REQ-F-015") @Tag("REQ-F-016") @Tag("REQ-F-017")
    @Tag("REQ-F-018") @Tag("REQ-F-019") @Tag("REQ-F-020") @Tag("REQ-F-021") @Tag("REQ-F-022")
    @Tag("REQ-F-023") @Tag("REQ-F-024") @Tag("REQ-F-025") @Tag("REQ-F-026") @Tag("REQ-F-029")
    @Tag("REQ-F-030") @Tag("REQ-F-031") @Tag("REQ-F-032") @Tag("REQ-F-033") @Tag("REQ-F-034")
    @Tag("REQ-F-035") @Tag("REQ-F-036") @Tag("REQ-F-037") @Tag("REQ-F-038") @Tag("REQ-F-039")
    @Tag("REQ-F-040") @Tag("REQ-F-041") @Tag("REQ-F-042") @Tag("REQ-F-043")
    void postEqualsCbtrn02c(String dataset, String inputDir, int processed, int rejected, int posted,
                            int categoryBalancesCreated, CapturedOutput output) throws Exception {
        Path input = REPO.resolve(inputDir);
        Path expected = EXPECTED.resolve(dataset);
        String database = database(dataset + "-post");
        load(input, database);

        int before = output.getOut().length();
        int exitCode = PostingApplication.run("post", "--input=" + input.resolve("dailytran.txt"),
                "--rejects=" + out.resolve("dalyrejs.txt"), database);
        String console = output.getOut().substring(before);

        export("accounts", "acctdata.txt", database);
        export("tcatbal", "tcatbal.txt", database);
        export("transactions", "transact.txt", database);

        assertThat(exitCode).as("exit code").isEqualTo(4)
                .isEqualTo(Integer.parseInt(Files.readString(expected.resolve("cbtrn02c.rc")).trim()));
        assertThat(console)
                .contains(String.format("TRANSACTIONS PROCESSED :%09d", processed))
                .contains(String.format("TRANSACTIONS REJECTED  :%09d", rejected));
        assertThat(console.lines().filter(l -> l.startsWith("TCATBAL record not found for key : ")))
                .hasSize(categoryBalancesCreated);
        RecordFileDiff.assertIdentical(dataset + "/cbtrn02c.console.txt",
                RecordFileDiff.read(expected.resolve("cbtrn02c.console.txt")),
                console.replace(System.lineSeparator(), "\n").getBytes(StandardCharsets.ISO_8859_1));

        RecordFileDiff.assertIdentical(dataset + "/dalyrejs.txt",
                expected.resolve("dalyrejs.txt"), out.resolve("dalyrejs.txt"));
        RecordFileDiff.assertIdentical(dataset + "/acctdata.txt",
                expected.resolve("acctdata.txt"), out.resolve("acctdata.txt"));
        RecordFileDiff.assertIdentical(dataset + "/tcatbal.txt",
                expected.resolve("tcatbal.txt"), out.resolve("tcatbal.txt"));

        byte[] transactions = RecordFileDiff.read(out.resolve("transact.txt"));
        RecordFileDiff.assertIdentical(dataset + "/transact.txt (bytes 305 to 330 blanked)",
                RecordFileDiff.blankTimestamps(RecordFileDiff.read(expected.resolve("transact.txt"))),
                RecordFileDiff.blankTimestamps(transactions));
        List<byte[]> records = RecordFileDiff.records(transactions);
        assertThat(records).hasSize(posted);
        assertThat(RecordFileDiff.records(RecordFileDiff.read(out.resolve("dalyrejs.txt")))).hasSize(rejected);
        for (byte[] record : records) {
            assertThat(new String(record, RecordFileDiff.TIMESTAMP_FROM - 1,
                    RecordFileDiff.TIMESTAMP_TO - RecordFileDiff.TIMESTAMP_FROM + 1, StandardCharsets.ISO_8859_1))
                    .matches(PROCESSING_TIMESTAMP);
        }
    }

    @ParameterizedTest(name = "verify on {0}: {2} lines, equal to CBTRN01C")
    @CsvSource({
            "sample, app/data/ASCII,   1807",
            "edge,   parity/data/edge,  143",
    })
    @Tag("REQ-F-001") @Tag("REQ-F-002") @Tag("REQ-F-003") @Tag("REQ-F-004") @Tag("REQ-F-005")
    @Tag("REQ-F-006") @Tag("REQ-F-007") @Tag("REQ-F-008") @Tag("REQ-F-009") @Tag("REQ-F-010")
    @Tag("REQ-F-011") @Tag("REQ-F-012")
    void verifyEqualsCbtrn01c(String dataset, String inputDir, int lines) throws Exception {
        Path input = REPO.resolve(inputDir);
        Path expected = EXPECTED.resolve(dataset);
        String database = database(dataset + "-verify");
        load(input, database);

        int exitCode = PostingApplication.run("verify", "--input=" + input.resolve("dailytran.txt"),
                "--output=" + out.resolve("cbtrn01c.console.txt"), database);

        assertThat(exitCode).as("exit code")
                .isEqualTo(Integer.parseInt(Files.readString(expected.resolve("cbtrn01c.rc")).trim()));
        RecordFileDiff.assertIdentical(dataset + "/cbtrn01c.console.txt",
                expected.resolve("cbtrn01c.console.txt"), out.resolve("cbtrn01c.console.txt"));
        assertThat(RecordFileDiff.records(RecordFileDiff.read(out.resolve("cbtrn01c.console.txt")))).hasSize(lines);
    }

    private static String database(String name) {
        return "--spring.datasource.url=jdbc:h2:mem:parity-" + name
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";
    }

    private static void load(Path input, String database) {
        assertThat(PostingApplication.run("load", "--accounts=" + input.resolve("acctdata.txt"),
                "--xref=" + input.resolve("cardxref.txt"), "--tcatbal=" + input.resolve("tcatbal.txt"), database))
                .as("load exit code").isZero();
    }

    private void export(String table, String file, String database) {
        assertThat(PostingApplication.run("export", table, "--output=" + out.resolve(file), database))
                .as("export " + table + " exit code").isZero();
    }
}
