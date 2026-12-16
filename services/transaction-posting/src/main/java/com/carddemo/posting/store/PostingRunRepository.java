package com.carddemo.posting.store;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Optional;

/** Table {@code posting_run}, key {@code run_id} (generated). */
@Repository
public class PostingRunRepository {

    private final JdbcTemplate jdbc;

    public PostingRunRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Inserts a run with the current time as start and returns its id. */
    public long start(String inputName) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO posting_run (input_name, started_at) VALUES (?, ?)", new String[]{"run_id"});
            ps.setString(1, inputName);
            ps.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now()));
            return ps;
        }, key);
        return key.getKey().longValue();
    }

    public void finish(long runId, int processed, int rejected, int returnCode) {
        jdbc.update("UPDATE posting_run SET finished_at = ?, processed = ?, rejected = ?, return_code = ? "
                + "WHERE run_id = ?", Timestamp.valueOf(LocalDateTime.now()), processed, rejected, returnCode, runId);
    }

    public Optional<PostingRun> findById(long runId) {
        return jdbc.query("SELECT run_id, input_name, started_at, finished_at, processed, rejected, return_code "
                        + "FROM posting_run WHERE run_id = ?",
                (rs, n) -> new PostingRun(rs.getLong(1), rs.getString(2),
                        rs.getTimestamp(3).toLocalDateTime(),
                        rs.getTimestamp(4) == null ? null : rs.getTimestamp(4).toLocalDateTime(),
                        (Integer) rs.getObject(5), (Integer) rs.getObject(6), (Integer) rs.getObject(7)),
                runId).stream().findFirst();
    }
}
