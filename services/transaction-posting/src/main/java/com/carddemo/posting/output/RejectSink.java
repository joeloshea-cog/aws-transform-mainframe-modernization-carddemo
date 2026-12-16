package com.carddemo.posting.output;

import java.nio.file.Path;

/** Receives the rejected transactions of one posting run, in input order (CBTRN02C 2500-WRITE-REJECT-REC). */
public interface RejectSink extends AutoCloseable {

    /**
     * Called once before the first record of a run.
     *
     * @param runId      the {@code posting_run} id
     * @param rejectFile where to write the reject file, or null for none (a REST run)
     */
    void open(long runId, Path rejectFile);

    /**
     * @param dailyRecord the 350-character input record, unchanged
     * @param reasonCode  the validation reason code, for example 102
     * @param description the reason text, unpadded
     */
    void reject(String dailyRecord, int reasonCode, String description);

    /** Called once after the last record of a run, also when the run failed. */
    @Override
    void close();
}
