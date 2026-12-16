package com.carddemo.posting.output;

import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.store.DailyReject;
import com.carddemo.posting.store.DailyRejectRepository;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Writes each reject to the reject file, one 430-character record per line, and to
 * {@code daily_reject} with the run id (CBTRN02C 2500-WRITE-REJECT-REC).
 *
 * <p>Like the COBOL, which opens DALYREJS for output, the file is created (and emptied) when the
 * run opens, so a run with no rejects leaves an empty file. One run at a time: posting runs
 * depend on each other's balances and cannot overlap.
 */
@Component
public class FileAndTableRejectSink implements RejectSink {

    private final DailyRejectRepository rejects;

    private boolean open;
    private long runId;
    private int seq;
    private Writer writer;

    public FileAndTableRejectSink(DailyRejectRepository rejects) {
        this.rejects = rejects;
    }

    @Override
    public synchronized void open(long runId, Path rejectFile) {
        if (open) {
            throw new IllegalStateException("Reject sink is already open for run " + this.runId);
        }
        try {
            writer = rejectFile == null ? null : Files.newBufferedWriter(rejectFile, RecordFile.CHARSET);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        this.runId = runId;
        this.seq = 0;
        this.open = true;
    }

    @Override
    public synchronized void reject(String dailyRecord, int reasonCode, String description) {
        if (!open) {
            throw new IllegalStateException("Reject sink is not open");
        }
        String record = RejectRecord.format(dailyRecord, reasonCode, description);
        rejects.insert(new DailyReject(runId, seq + 1, dailyRecord, reasonCode, RejectRecord.description(description)));
        seq++;
        if (writer != null) {
            try {
                writer.write(record);
                writer.write('\n');
                // Flushed per record so the file holds every reject written before a failed run stopped.
                writer.flush();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    @Override
    public synchronized void close() {
        Writer w = writer;
        writer = null;
        open = false;
        if (w != null) {
            try {
                w.close();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}
