package com.carddemo.posting.store;

import java.time.LocalDateTime;

/** A row of {@code posting_run}. The last four fields are null until the run has finished. */
public record PostingRun(long runId, String inputName, LocalDateTime startedAt, LocalDateTime finishedAt,
                         Integer processed, Integer rejected, Integer returnCode) {
}
