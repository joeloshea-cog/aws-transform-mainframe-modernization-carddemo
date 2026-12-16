package com.carddemo.posting.run;

import com.carddemo.posting.PostingApplication;
import com.carddemo.posting.SampleData;
import com.carddemo.posting.posting.TransactionPoster;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import static org.assertj.core.api.Assertions.assertThat;

/** Starts the whole application the way the jar's main method does, with the stubs in place. */
@ExtendWith(OutputCaptureExtension.class)
class PostCommandTest {

    /** The stub validator looks nothing up, so the real poster cannot be used with it. */
    @TestConfiguration
    static class NoPosting {
        @Bean
        @Primary
        TransactionPoster noPosting() {
            return (transaction, validation) -> { };
        }
    }

    @Test
    void postOnTheSampleFileReads300RecordsAndExitsZero(CapturedOutput output) {
        int exitCode = PostingApplication.run("post", "--input=" + SampleData.DAILY_TRANSACTIONS,
                "--spring.main.sources=" + NoPosting.class.getName());

        assertThat(exitCode).isZero();
        assertThat(output.getOut()).contains("RECORDS READ :300");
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

    @Test
    void aCommandThatThrowsExitsWithFailureCode() {
        assertThat(PostingApplication.run("post", "--input=no-such-file.txt"))
                .isEqualTo(CommandDispatcher.EXIT_FAILURE);
    }
}
