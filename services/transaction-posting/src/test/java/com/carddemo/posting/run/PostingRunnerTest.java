package com.carddemo.posting.run;

import com.carddemo.posting.SampleData;
import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.store.PostingRun;
import com.carddemo.posting.store.PostingRunRepository;
import com.carddemo.posting.store.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The run loop against fakes of the validator, poster and reject sink (plan S2, checks 1 to 4 and 6). */
@SpringBootTest(properties = "posting.test.fakes=true")
@Tag("REQ-F-013") @Tag("REQ-F-014") @Tag("REQ-F-015")
@Tag("REQ-F-029") @Tag("REQ-F-030") @Tag("REQ-F-031") @Tag("REQ-F-032")
class PostingRunnerTest {

    @Autowired PostingRunner runner;
    @Autowired Fakes.FakeValidator validator;
    @Autowired Fakes.FakePoster poster;
    @Autowired Fakes.FakeRejectSink rejectSink;
    @Autowired PostingRunRepository runs;
    @Autowired TransactionRepository transactions;

    @TempDir Path tmp;

    private final ByteArrayOutputStream console = new ByteArrayOutputStream();
    private List<String> sample;

    @BeforeEach
    void reset() {
        validator.reset();
        poster.reset();
        rejectSink.reset();
        sample = RecordFile.readLines(SampleData.DAILY_TRANSACTIONS);
    }

    private RunResult run(Path input) {
        return runner.run(input.toString(), input, null, new PrintStream(console, true, RecordFile.CHARSET));
    }

    private List<String> consoleLines() {
        return console.toString(RecordFile.CHARSET).lines().toList();
    }

    private static List<String> ids(List<String> records) {
        return records.stream().map(r -> r.substring(0, 16)).toList();
    }

    private Path file(List<String> records) {
        Path file = tmp.resolve("daily.txt");
        RecordFile.write(file, records);
        return file;
    }

    @Test
    void check1_acceptEverything_postsAll300InFileOrderAndNeverRejects() {
        RunResult result = run(SampleData.DAILY_TRANSACTIONS);

        assertThat(sample).hasSize(300);
        assertThat(poster.postedIds).containsExactlyElementsOf(ids(sample));
        assertThat(rejectSink.rejects).isEmpty();
        assertThat(result.processed()).isEqualTo(300);
        assertThat(result.rejected()).isZero();
        assertThat(result.returnCode()).isZero();
        assertThat(rejectSink.opened).isEqualTo(1);
        assertThat(rejectSink.closed).isEqualTo(1);
    }

    @Test
    void check2_rejectEveryThird_reports300ProcessedAnd100RejectedWithReturnCode4() {
        validator.rejectEvery = 3;

        RunResult result = run(SampleData.DAILY_TRANSACTIONS);

        assertThat(result.processed()).isEqualTo(300);
        assertThat(result.rejected()).isEqualTo(100);
        assertThat(result.returnCode()).isEqualTo(4);
        List<String> expectedRejects = new ArrayList<>();
        List<String> expectedPosted = new ArrayList<>();
        for (int i = 0; i < sample.size(); i++) {
            ((i + 1) % 3 == 0 ? expectedRejects : expectedPosted).add(sample.get(i));
        }
        assertThat(rejectSink.rejects).containsExactlyElementsOf(expectedRejects);
        assertThat(poster.postedIds).containsExactlyElementsOf(ids(expectedPosted));
        PostingRun stored = runs.findById(result.runId()).orElseThrow();
        assertThat(stored.processed()).isEqualTo(300);
        assertThat(stored.rejected()).isEqualTo(100);
        assertThat(stored.returnCode()).isEqualTo(4);
        assertThat(stored.finishedAt()).isNotNull();
    }

    @Test
    void check3_missingInputFile_stopsWithACodeThatIsNeither0Nor4AndProcessesNothing() {
        RunResult result = run(tmp.resolve("no-such-file.txt"));

        assertThat(result.returnCode()).isNotIn(0, 4);
        assertThat(result.failed()).isTrue();
        assertThat(result.processed()).isZero();
        assertThat(poster.postedIds).isEmpty();
        assertThat(consoleLines()).containsSubsequence("ERROR OPENING DALYTRAN", "ABENDING PROGRAM");
        assertThat(runs.findById(result.runId()).orElseThrow().returnCode()).isEqualTo(result.returnCode());
    }

    @Test
    void check3_lineThatIsNot350Characters_stopsTheRunAndNothingAfterItIsProcessed() {
        for (String badLine : List.of(sample.get(5).substring(0, 349), sample.get(5) + " ", "")) {
            reset();
            console.reset();
            validator.rejectEvery = 2;
            List<String> records = new ArrayList<>(sample.subList(0, 10));
            records.set(5, badLine);

            RunResult result = run(file(records));

            assertThat(result.returnCode()).isNotIn(0, 4);
            assertThat(result.processed()).isEqualTo(5);
            assertThat(result.rejected()).isEqualTo(2);
            assertThat(poster.postedIds).containsExactlyElementsOf(ids(List.of(sample.get(0), sample.get(2), sample.get(4))));
            assertThat(rejectSink.rejects).containsExactly(sample.get(1), sample.get(3));
            assertThat(rejectSink.closed).isEqualTo(1);
            assertThat(consoleLines()).last().isEqualTo("ABENDING PROGRAM");
            assertThat(consoleLines()).noneMatch(l -> l.startsWith("TRANSACTIONS"));
        }
    }

    @Test
    void check4_consoleShowsTheCobolCountLinesWithNineDigits() {
        validator.rejectEvery = 3;

        run(SampleData.DAILY_TRANSACTIONS);

        assertThat(consoleLines()).containsExactly(
                "START OF EXECUTION OF PROGRAM CBTRN02C",
                "TRANSACTIONS PROCESSED :000000300",
                "TRANSACTIONS REJECTED  :000000100",
                "END OF EXECUTION OF PROGRAM CBTRN02C");
    }

    @Test
    void check6_postingFailureOnRecordN_leaves1ToNMinus1CommittedAndNNotCommitted() {
        int n = 7;
        poster.failOnCall = n;

        RunResult result = run(SampleData.DAILY_TRANSACTIONS);

        // The fake wrote record N's row before it threw, so its absence shows the rollback.
        assertThat(poster.postedIds).hasSize(n);
        assertThat(ids(transactions.findAll().stream().map(t -> t.format()).toList()))
                .containsExactlyInAnyOrderElementsOf(ids(sample.subList(0, n - 1)));
        assertThat(result.returnCode()).isNotIn(0, 4);
        assertThat(result.processed()).isEqualTo(n);
        assertThat(result.error()).contains("fake posting failure");
        assertThat(rejectSink.closed).isEqualTo(1);
        assertThat(consoleLines()).last().isEqualTo("ABENDING PROGRAM");
    }

    @Test
    void anEmptyFileIsARunOfZeroRecords() {
        RunResult result = run(file(List.of()));

        assertThat(result.returnCode()).isZero();
        assertThat(consoleLines()).contains("TRANSACTIONS PROCESSED :000000000", "TRANSACTIONS REJECTED  :000000000");
    }
}
