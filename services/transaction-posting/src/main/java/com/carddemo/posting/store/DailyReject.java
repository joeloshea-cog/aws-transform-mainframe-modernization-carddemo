package com.carddemo.posting.store;

/**
 * A row of {@code daily_reject}.
 *
 * @param seq         position among the run's rejects, from 1
 * @param tranData    the 350-character input record
 * @param reasonDesc  the reason text, unpadded
 */
public record DailyReject(long runId, int seq, String tranData, int reasonCode, String reasonDesc) {
}
