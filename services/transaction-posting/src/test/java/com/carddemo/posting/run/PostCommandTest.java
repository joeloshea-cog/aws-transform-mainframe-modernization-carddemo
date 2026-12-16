package com.carddemo.posting.run;

import com.carddemo.posting.PostingApplication;
import com.carddemo.posting.SampleData;
import com.carddemo.posting.record.RecordFile;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Starts the whole application the way the jar's main method does; the value returned is the exit code. */
@ExtendWith(OutputCaptureExtension.class)
@Tag("REQ-F-013") @Tag("REQ-F-014") @Tag("REQ-F-015")
@Tag("REQ-F-029") @Tag("REQ-F-030") @Tag("REQ-F-031") @Tag("REQ-F-032")
class PostCommandTest {

    private static final String INPUT = "--input=" + SampleData.DAILY_TRANSACTIONS;
    private static final String FAKES = "--posting.test.fakes=true";

    /** S0 check 5 with the real validator, poster and reject sink in place of the stubs. */
    @Test
    void postOnTheLoadedSampleFileProcesses300AndExitsFour(CapturedOutput output) {
        String database = "--spring.datasource.url=jdbc:h2:mem:postcommand;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        assertThat(PostingApplication.run("load", "--accounts=" + SampleData.ACCOUNTS,
                "--xref=" + SampleData.CARD_XREF, "--tcatbal=" + SampleData.TRAN_CAT_BALANCES, database)).isZero();

        int exitCode = PostingApplication.run("post", INPUT, database);

        assertThat(exitCode).isEqualTo(4);
        assertThat(output.getOut()).contains("TRANSACTIONS PROCESSED :000000300");
    }

    @Test
    void check2_noRejects_exitCodeIs0(CapturedOutput output) {
        int exitCode = PostingApplication.run("post", INPUT, FAKES);

        assertThat(exitCode).isZero();
        assertThat(output.getOut()).endsWith(String.format("TRANSACTIONS PROCESSED :000000300%n"
                + "TRANSACTIONS REJECTED  :000000000%nEND OF EXECUTION OF PROGRAM CBTRN02C%n"));
    }

    @Test
    void check2and4_everyThirdRejected_exitCodeIs4AndOutputEndsWithTheCountLines(CapturedOutput output) {
        int exitCode = PostingApplication.run("post", INPUT, FAKES, "--posting.test.reject-every=3");

        assertThat(exitCode).isEqualTo(4);
        assertThat(output.getOut()).endsWith(String.format("TRANSACTIONS PROCESSED :000000300%n"
                + "TRANSACTIONS REJECTED  :000000100%nEND OF EXECUTION OF PROGRAM CBTRN02C%n"));
    }

    @Test
    void check3_missingInputFile_exitCodeIsNeither0Nor4(CapturedOutput output) {
        int exitCode = PostingApplication.run("post", "--input=no-such-file.txt", FAKES);

        assertThat(exitCode).isEqualTo(16);
        assertThat(output.getOut()).doesNotContain("TRANSACTIONS PROCESSED");
    }

    @Test
    void check3_shortLine_exitCodeIsNeither0Nor4(@TempDir Path tmp, CapturedOutput output) {
        List<String> records = new ArrayList<>(RecordFile.readLines(SampleData.DAILY_TRANSACTIONS).subList(0, 4));
        records.set(2, records.get(2).substring(0, 300));
        Path file = tmp.resolve("daily.txt");
        RecordFile.write(file, records);

        int exitCode = PostingApplication.run("post", "--input=" + file, FAKES);

        assertThat(exitCode).isEqualTo(16);
        assertThat(output.getOut()).contains("ERROR READING DALYTRAN FILE").doesNotContain("TRANSACTIONS PROCESSED");
        assertThat(output.getErr()).contains("line 3 is 300 characters, not 350");
    }

    @Test
    void loadCommandReportsFiftyRowsPerTable(CapturedOutput output) {
        int exitCode = PostingApplication.run("load", "--accounts=" + SampleData.ACCOUNTS,
                "--xref=" + SampleData.CARD_XREF, "--tcatbal=" + SampleData.TRAN_CAT_BALANCES);

        assertThat(exitCode).isZero();
        assertThat(output.getOut()).contains("LOADED account:50 card_xref:50 tran_cat_balance:50");
    }

    @Test
    void unknownCommandAndMissingOptionExitWithUsageCode() {
        assertThat(PostingApplication.run("nosuch")).isEqualTo(CommandDispatcher.EXIT_USAGE);
        assertThat(PostingApplication.run("post")).isEqualTo(CommandDispatcher.EXIT_USAGE);
    }
}
