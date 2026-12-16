package com.carddemo.posting.store;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Table {@code daily_reject}, key (run_id, seq). */
@Repository
public class DailyRejectRepository {

    private final JdbcTemplate jdbc;

    public DailyRejectRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(DailyReject r) {
        jdbc.update("INSERT INTO daily_reject (run_id, seq, tran_data, reason_code, reason_desc) VALUES (?,?,?,?,?)",
                r.runId(), r.seq(), r.tranData(), r.reasonCode(), r.reasonDesc());
    }

    /** The rejects of one run in input order. */
    public List<DailyReject> findByRunId(long runId) {
        return jdbc.query("SELECT run_id, seq, tran_data, reason_code, reason_desc FROM daily_reject "
                        + "WHERE run_id = ? ORDER BY seq",
                (rs, n) -> new DailyReject(rs.getLong(1), rs.getInt(2), rs.getString(3), rs.getInt(4),
                        rs.getString(5)), runId);
    }
}
