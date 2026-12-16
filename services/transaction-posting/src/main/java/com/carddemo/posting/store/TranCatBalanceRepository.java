package com.carddemo.posting.store;

import com.carddemo.posting.record.TranCatBalanceRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Table {@code tran_cat_balance}, key (acct_id, type_cd, cat_cd). */
@Repository
public class TranCatBalanceRepository {

    private static final String COLUMNS = "acct_id, type_cd, cat_cd, balance, filler";

    private static final RowMapper<TranCatBalanceRecord> MAPPER = (rs, n) -> new TranCatBalanceRecord(
            rs.getString(1), rs.getString(2), rs.getString(3), rs.getBigDecimal(4), rs.getString(5));

    private final JdbcTemplate jdbc;

    public TranCatBalanceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<TranCatBalanceRecord> find(String acctId, String typeCd, String catCd) {
        return jdbc.query("SELECT " + COLUMNS + " FROM tran_cat_balance "
                        + "WHERE acct_id = ? AND type_cd = ? AND cat_cd = ?", MAPPER, acctId, typeCd, catCd)
                .stream().findFirst();
    }

    /** All rows in key order. */
    public List<TranCatBalanceRecord> findAll() {
        return jdbc.query("SELECT " + COLUMNS + " FROM tran_cat_balance ORDER BY acct_id, type_cd, cat_cd", MAPPER);
    }

    /** Fails with {@link org.springframework.dao.DuplicateKeyException} if the key exists. */
    public void insert(TranCatBalanceRecord b) {
        jdbc.update("INSERT INTO tran_cat_balance (" + COLUMNS + ") VALUES (?,?,?,?,?)",
                b.acctId(), b.typeCd(), b.catCd(), b.balance(), b.filler());
    }

    /** Rewrites balance and filler of the row with this key. Returns false if there is no such row. */
    public boolean update(TranCatBalanceRecord b) {
        return jdbc.update("UPDATE tran_cat_balance SET balance = ?, filler = ? "
                        + "WHERE acct_id = ? AND type_cd = ? AND cat_cd = ?",
                b.balance(), b.filler(), b.acctId(), b.typeCd(), b.catCd()) == 1;
    }

    public long count() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM tran_cat_balance", Long.class);
    }

    public void deleteAll() {
        jdbc.update("DELETE FROM tran_cat_balance");
    }
}
