package com.carddemo.posting.output;

import com.carddemo.posting.SampleData;
import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.store.DailyReject;
import com.carddemo.posting.store.DailyRejectRepository;
import com.carddemo.posting.store.PostingRunRepository;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** S5 checks 2 and 4: the reject file, the {@code daily_reject} rows and the REST view of them. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Tag("REQ-F-020")
@Tag("REQ-F-037")
class RejectSinkTest {

    private static final List<String> INPUT = RecordFile.readLines(SampleData.DAILY_TRANSACTIONS);
    private static final String[] DESCRIPTIONS = {"INVALID CARD NUMBER FOUND", "ACCOUNT RECORD NOT FOUND",
            "OVERLIMIT TRANSACTION", "TRANSACTION RECEIVED AFTER ACCT EXPIRATION"};

    @Autowired RejectSink sink;
    @Autowired PostingRunRepository runs;
    @Autowired DailyRejectRepository rejects;
    @Autowired TestRestTemplate rest;
    @TempDir Path dir;

    @Test
    void theSinkBeanReplacesTheStub() {
        assertThat(sink).isInstanceOf(FileAndTableRejectSink.class);
    }

    @Test
    void rejectsAreWrittenInInputOrderOnePerLineAndStoredWithTheRunId() throws IOException {
        long otherRun = rejectEveryNth(50, null);
        Path file = dir.resolve("dalyrejs.txt");
        long runId = rejectEveryNth(7, file);

        byte[] bytes = Files.readAllBytes(file);
        List<String> lines = RecordFile.readLines(file);
        assertThat(lines).hasSize(42);
        assertThat(bytes).hasSize(42 * 431);
        for (int i = 0; i < 42; i++) {
            assertThat(bytes[i * 431 + 430]).isEqualTo((byte) '\n');
            int code = 100 + i % 4;
            assertThat(lines.get(i)).isEqualTo(RejectRecord.format(INPUT.get(i * 7 + 6), code, DESCRIPTIONS[i % 4]));
        }

        List<DailyReject> rows = rejects.findByRunId(runId);
        assertThat(rows).hasSize(42);
        for (int i = 0; i < 42; i++) {
            assertThat(rows.get(i)).isEqualTo(
                    new DailyReject(runId, i + 1, INPUT.get(i * 7 + 6), 100 + i % 4, DESCRIPTIONS[i % 4]));
        }
        assertThat(rejects.findByRunId(otherRun)).hasSize(6).allMatch(r -> r.runId() == otherRun);
    }

    @Test
    void theRestEndpointReturnsTheSameRecordsAsTheFile() throws IOException {
        Path file = dir.resolve("dalyrejs.txt");
        long runId = rejectEveryNth(3, file);

        ResponseEntity<byte[]> response = rest.getForEntity("/runs/{id}/rejects", byte[].class, runId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getContentType().toString()).isEqualTo("text/plain;charset=ISO-8859-1");
        assertThat(response.getBody()).hasSize(100 * 431).isEqualTo(Files.readAllBytes(file));
    }

    @Test
    void aRunWithNoRejectsLeavesAnEmptyFileAndAnEmptyRestBody() throws IOException {
        Path file = dir.resolve("dalyrejs.txt");
        Files.writeString(file, "left over from an earlier run\n");
        long runId = runs.start("none");
        sink.open(runId, file);
        sink.close();

        assertThat(Files.size(file)).isZero();
        assertThat(rejects.findByRunId(runId)).isEmpty();
        ResponseEntity<byte[]> response = rest.getForEntity("/runs/{id}/rejects", byte[].class, runId);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNullOrEmpty();
    }

    @Test
    void anUnknownRunIs404() {
        assertThat(rest.getForEntity("/runs/{id}/rejects", String.class, 987654321L).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void withNoFileRejectsAreStillStoredAndServed() {
        long runId = rejectEveryNth(100, null);

        assertThat(rejects.findByRunId(runId)).extracting(DailyReject::tranData)
                .containsExactly(INPUT.get(99), INPUT.get(199), INPUT.get(299));
        String body = new String(rest.getForObject("/runs/{id}/rejects", byte[].class, runId), RecordFile.CHARSET);
        assertThat(body).isEqualTo(RejectRecord.format(INPUT.get(99), 100, DESCRIPTIONS[0]) + "\n"
                + RejectRecord.format(INPUT.get(199), 101, DESCRIPTIONS[1]) + "\n"
                + RejectRecord.format(INPUT.get(299), 102, DESCRIPTIONS[2]) + "\n");
    }

    @Test
    void rejectsWrittenBeforeAFailureAreInTheFileAndTheSinkCanBeReusedAfterClose() throws IOException {
        Path file = dir.resolve("dalyrejs.txt");
        long runId = runs.start("fails");
        sink.open(runId, file);
        try {
            sink.reject(INPUT.get(0), 102, DESCRIPTIONS[2]);
            assertThat(Files.size(file)).isEqualTo(431);
            assertThatThrownBy(() -> sink.reject("short", 102, DESCRIPTIONS[2]))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> sink.open(runId, file)).isInstanceOf(IllegalStateException.class);
        } finally {
            sink.close();
        }
        assertThat(Files.size(file)).isEqualTo(431);
        assertThat(rejects.findByRunId(runId)).hasSize(1);
        assertThatThrownBy(() -> sink.reject(INPUT.get(1), 102, DESCRIPTIONS[2]))
                .isInstanceOf(IllegalStateException.class);

        long next = rejectEveryNth(150, dir.resolve("next.txt"));
        assertThat(rejects.findByRunId(next)).extracting(DailyReject::seq).containsExactly(1, 2);
    }

    @Test
    void aRejectFileThatCannotBeCreatedFailsTheOpenAndLeavesTheSinkClosed() {
        long runId = runs.start("bad path");
        assertThatThrownBy(() -> sink.open(runId, dir.resolve("no-such-dir/dalyrejs.txt")))
                .isInstanceOf(UncheckedIOException.class);
        sink.open(runId, null);
        sink.close();
    }

    /** Rejects records n, 2n, ... of the sample file, cycling through the four COBOL reasons. */
    private long rejectEveryNth(int n, Path file) {
        long runId = runs.start(SampleData.DAILY_TRANSACTIONS.toString());
        sink.open(runId, file);
        try {
            int rejected = 0;
            for (int i = n - 1; i < INPUT.size(); i += n) {
                sink.reject(INPUT.get(i), 100 + rejected % 4, DESCRIPTIONS[rejected % 4]);
                rejected++;
            }
        } finally {
            sink.close();
        }
        return runId;
    }
}
