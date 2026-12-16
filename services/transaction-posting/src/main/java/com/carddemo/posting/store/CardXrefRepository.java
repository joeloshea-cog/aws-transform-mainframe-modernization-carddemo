package com.carddemo.posting.store;

import com.carddemo.posting.record.CardXrefRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Table {@code card_xref}, key {@code card_num}. */
@Repository
public class CardXrefRepository {

    private static final String COLUMNS = "card_num, cust_id, acct_id, filler";

    private static final RowMapper<CardXrefRecord> MAPPER = (rs, n) -> new CardXrefRecord(
            rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4));

    private final JdbcTemplate jdbc;

    public CardXrefRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<CardXrefRecord> findByCardNum(String cardNum) {
        return jdbc.query("SELECT " + COLUMNS + " FROM card_xref WHERE card_num = ?", MAPPER, cardNum)
                .stream().findFirst();
    }

    /** All rows in key order. */
    public List<CardXrefRecord> findAll() {
        return jdbc.query("SELECT " + COLUMNS + " FROM card_xref ORDER BY card_num", MAPPER);
    }

    /** Fails with {@link org.springframework.dao.DuplicateKeyException} if the card number exists. */
    public void insert(CardXrefRecord x) {
        jdbc.update("INSERT INTO card_xref (" + COLUMNS + ") VALUES (?,?,?,?)",
                x.cardNum(), x.custId(), x.acctId(), x.filler());
    }

    public long count() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM card_xref", Long.class);
    }

    public void deleteAll() {
        jdbc.update("DELETE FROM card_xref");
    }
}
