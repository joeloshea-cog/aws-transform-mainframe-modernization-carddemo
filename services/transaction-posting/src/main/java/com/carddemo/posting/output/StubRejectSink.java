package com.carddemo.posting.output;

import java.nio.file.Path;

/** Stub until S5: drops every reject. */
public class StubRejectSink implements RejectSink {

    @Override
    public void open(long runId, Path rejectFile) {
    }

    @Override
    public void reject(String dailyRecord, int reasonCode, String description) {
    }

    @Override
    public void close() {
    }
}
