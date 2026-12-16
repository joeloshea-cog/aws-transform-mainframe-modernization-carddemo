package com.carddemo.posting.store;

import com.carddemo.posting.record.AccountRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Table {@code account}, key {@code acct_id}. */
@Repository
public class AccountRepository {

    private static final String COLUMNS = "acct_id, active_status, curr_bal, credit_limit, cash_credit_limit, "
            + "open_date, expiration_date, reissue_date, curr_cyc_credit, curr_cyc_debit, addr_zip, group_id, filler";

    private static final RowMapper<AccountRecord> MAPPER = (rs, n) -> new AccountRecord(
            rs.getString(1), rs.getString(2), rs.getBigDecimal(3), rs.getBigDecimal(4), rs.getBigDecimal(5),
            rs.getString(6), rs.getString(7), rs.getString(8), rs.getBigDecimal(9), rs.getBigDecimal(10),
            rs.getString(11), rs.getString(12), rs.getString(13));

    private final JdbcTemplate jdbc;

    public AccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<AccountRecord> findById(String acctId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM account WHERE acct_id = ?", MAPPER, acctId)
                .stream().findFirst();
    }

    /** All rows in key order. */
    public List<AccountRecord> findAll() {
        return jdbc.query("SELECT " + COLUMNS + " FROM account ORDER BY acct_id", MAPPER);
    }

    /** Fails with {@link org.springframework.dao.DuplicateKeyException} if the id exists. */
    public void insert(AccountRecord a) {
        jdbc.update("INSERT INTO account (" + COLUMNS + ") VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)",
                a.id(), a.activeStatus(), a.currBal(), a.creditLimit(), a.cashCreditLimit(), a.openDate(),
                a.expirationDate(), a.reissueDate(), a.currCycCredit(), a.currCycDebit(), a.addrZip(),
                a.groupId(), a.filler());
    }

    /** Rewrites every column of the row with this id. Returns false if there is no such row. */
    public boolean update(AccountRecord a) {
        return jdbc.update("UPDATE account SET active_status = ?, curr_bal = ?, credit_limit = ?, "
                        + "cash_credit_limit = ?, open_date = ?, expiration_date = ?, reissue_date = ?, "
                        + "curr_cyc_credit = ?, curr_cyc_debit = ?, addr_zip = ?, group_id = ?, filler = ? "
                        + "WHERE acct_id = ?",
                a.activeStatus(), a.currBal(), a.creditLimit(), a.cashCreditLimit(), a.openDate(),
                a.expirationDate(), a.reissueDate(), a.currCycCredit(), a.currCycDebit(), a.addrZip(),
                a.groupId(), a.filler(), a.id()) == 1;
    }

    public long count() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM account", Long.class);
    }

    public void deleteAll() {
        jdbc.update("DELETE FROM account");
    }
}
