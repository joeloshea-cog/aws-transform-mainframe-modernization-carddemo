package com.carddemo.posting.run;

/**
 * Outcome of one posting run. {@code returnCode} is 0, 4 (at least one reject) or
 * {@link PostingRunner#RC_FAILED}; {@code error} is null unless the run failed.
 */
public record RunResult(long runId, int processed, int rejected, int returnCode, String error) {

    public boolean failed() {
        return error != null;
    }
}
