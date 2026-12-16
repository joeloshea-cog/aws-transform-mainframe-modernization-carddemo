package com.carddemo.posting.store;

import com.carddemo.posting.record.TransactionRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Table {@code transaction} (the transaction master), key {@code tran_id}. */
@Repository
public class TransactionRepository {

    private static final String COLUMNS = "tran_id, type_cd, cat_cd, source, description, amount, merchant_id, "
            + "merchant_name, merchant_city, merchant_zip, card_num, orig_ts, proc_ts, filler";

    private static final RowMapper<TransactionRecord> MAPPER = (rs, n) -> new TransactionRecord(
            rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
            rs.getBigDecimal(6), rs.getString(7), rs.getString(8), rs.getString(9), rs.getString(10),
            rs.getString(11), rs.getString(12), rs.getString(13), rs.getString(14));

    private final JdbcTemplate jdbc;

    public TransactionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<TransactionRecord> findById(String tranId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM transaction WHERE tran_id = ?", MAPPER, tranId)
                .stream().findFirst();
    }

    /** All rows in key order. */
    public List<TransactionRecord> findAll() {
        return jdbc.query("SELECT " + COLUMNS + " FROM transaction ORDER BY tran_id", MAPPER);
    }

    /** Fails with {@link org.springframework.dao.DuplicateKeyException} if the id exists. */
    public void insert(TransactionRecord t) {
        jdbc.update("INSERT INTO transaction (" + COLUMNS + ") VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                t.id(), t.typeCd(), t.catCd(), t.source(), t.description(), t.amount(), t.merchantId(),
                t.merchantName(), t.merchantCity(), t.merchantZip(), t.cardNum(), t.origTs(), t.procTs(),
                t.filler());
    }

    public long count() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM transaction", Long.class);
    }

    public void deleteAll() {
        jdbc.update("DELETE FROM transaction");
    }
}
