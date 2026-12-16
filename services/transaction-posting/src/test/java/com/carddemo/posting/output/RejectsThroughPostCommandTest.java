package com.carddemo.posting.output;

import com.carddemo.posting.SampleData;
import com.carddemo.posting.posting.TransactionPoster;
import com.carddemo.posting.record.DailyTransactionRecord;
import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.run.CommandDispatcher;
import com.carddemo.posting.store.DailyReject;
import com.carddemo.posting.store.DailyRejectRepository;
import com.carddemo.posting.validation.TransactionValidator;
import com.carddemo.posting.validation.ValidationResult;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * S5 checks 2 and 4 through the {@code post} command: a fake validator rejects every third record
 * of the sample file and the real sink receives them from the run loop.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(RejectsThroughPostCommandTest.Fakes.class)
@Tag("REQ-F-020")
@Tag("REQ-F-037")
class RejectsThroughPostCommandTest {

    @TestConfiguration
    static class Fakes {
        @Bean
        @Primary
        TransactionValidator everyThirdRejected() {
            AtomicInteger count = new AtomicInteger();
            return (DailyTransactionRecord t) -> count.incrementAndGet() % 3 == 0
                    ? ValidationResult.rejected(102, "OVERLIMIT TRANSACTION", null, null)
                    : ValidationResult.valid(null, null);
        }

        /** The fake validator looks nothing up, so the real poster would refuse its results. */
        @Bean
        @Primary
        TransactionPoster noPosting() {
            return (transaction, validation) -> { };
        }
    }

    @Autowired CommandDispatcher dispatcher;
    @Autowired DailyRejectRepository rejects;
    @Autowired JdbcTemplate jdbc;
    @Autowired TestRestTemplate rest;
    @TempDir Path dir;

    @Test
    void postWritesTheRejectFileTheTableRowsAndTheRestBodyAlike() throws Exception {
        Path file = dir.resolve("dalyrejs.txt");

        dispatcher.dispatch("post", "--input=" + SampleData.DAILY_TRANSACTIONS, "--rejects=" + file);

        List<String> input = RecordFile.readLines(SampleData.DAILY_TRANSACTIONS);
        List<String> expected = new ArrayList<>();
        for (int i = 2; i < input.size(); i += 3) {
            expected.add(input.get(i) + "0102OVERLIMIT TRANSACTION" + " ".repeat(55));
        }
        assertThat(RecordFile.readLines(file)).hasSize(100).isEqualTo(expected);

        long runId = jdbc.queryForObject("SELECT MAX(run_id) FROM posting_run", Long.class);
        List<DailyReject> rows = rejects.findByRunId(runId);
        assertThat(rows).hasSize(100);
        assertThat(rows).extracting(DailyReject::seq).first().isEqualTo(1);
        assertThat(rows).extracting(DailyReject::seq).last().isEqualTo(100);
        assertThat(rows).extracting(DailyReject::tranData).first().isEqualTo(input.get(2));
        assertThat(rows).extracting(DailyReject::tranData).last().isEqualTo(input.get(299));

        assertThat(rest.getForObject("/runs/{id}/rejects", byte[].class, runId))
                .isEqualTo(Files.readAllBytes(file));
    }
}
