package com.carddemo.posting.posting;

import com.carddemo.posting.record.AccountRecord;
import com.carddemo.posting.record.DailyTransactionRecord;
import com.carddemo.posting.record.TranCatBalanceRecord;
import com.carddemo.posting.record.TransactionRecord;
import com.carddemo.posting.store.AccountRepository;
import com.carddemo.posting.store.TranCatBalanceRepository;
import com.carddemo.posting.store.TransactionRepository;
import com.carddemo.posting.validation.ValidationResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * CBTRN02C 2000-POST-TRANSACTION. Writes in the COBOL order: category balance (2700), account (2800),
 * transaction (2900). The account is the one the validator read, as in COBOL, which rewrites the
 * record it holds in memory. The caller owns the database transaction.
 */
@Component
public class DatabaseTransactionPoster implements TransactionPoster {

    /** COBOL INITIALIZE on TRAN-CAT-BAL-RECORD leaves zeros in its FILLER PIC X(22). */
    static final String NEW_CATEGORY_BALANCE_FILLER = "0".repeat(22);

    private static final Logger log = LoggerFactory.getLogger(DatabaseTransactionPoster.class);
    private static final DateTimeFormatter TO_SECONDS = DateTimeFormatter.ofPattern("uuuu-MM-dd-HH.mm.ss");

    private final TranCatBalanceRepository tranCatBalances;
    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final Clock clock;

    public DatabaseTransactionPoster(TranCatBalanceRepository tranCatBalances, AccountRepository accounts,
                                     TransactionRepository transactions, Clock clock) {
        this.tranCatBalances = tranCatBalances;
        this.accounts = accounts;
        this.transactions = transactions;
        this.clock = clock;
    }

    @Override
    public void post(DailyTransactionRecord transaction, ValidationResult validation) {
        if (!validation.isValid() || validation.xref() == null || validation.account() == null) {
            throw new IllegalArgumentException("Transaction " + transaction.id()
                    + " cannot be posted: it needs a valid result with its cross-reference and account");
        }
        String processingTs = db2Timestamp(clock.now());

        updateCategoryBalance(validation.xref().acctId(), transaction);
        updateAccount(validation.account(), transaction.amount());
        // The FILLER of TRAN-RECORD is never moved from the daily record; GnuCOBOL leaves it blank.
        transactions.insert(new TransactionRecord(transaction.id(), transaction.typeCd(), transaction.catCd(),
                transaction.source(), transaction.description(), transaction.amount(), transaction.merchantId(),
                transaction.merchantName(), transaction.merchantCity(), transaction.merchantZip(),
                transaction.cardNum(), transaction.origTs(), processingTs, ""));
    }

    /** Z-GET-DB2-FORMAT-TIMESTAMP: {@code YYYY-MM-DD-HH.MM.SS.hh0000}, hh being hundredths of a second. */
    static String db2Timestamp(LocalDateTime now) {
        return String.format("%s.%02d0000", TO_SECONDS.format(now), now.getNano() / 10_000_000);
    }

    private void updateCategoryBalance(String acctId, DailyTransactionRecord transaction) {
        Optional<TranCatBalanceRecord> existing =
                tranCatBalances.find(acctId, transaction.typeCd(), transaction.catCd());
        if (existing.isEmpty()) {
            System.out.println("TCATBAL record not found for key : "
                    + acctId + transaction.typeCd() + transaction.catCd() + ".. Creating.");
            tranCatBalances.insert(new TranCatBalanceRecord(acctId, transaction.typeCd(), transaction.catCd(),
                    transaction.amount(), NEW_CATEGORY_BALANCE_FILLER));
            return;
        }
        TranCatBalanceRecord balance = existing.get();
        if (!tranCatBalances.update(balance.withBalance(balance.balance().add(transaction.amount())))) {
            throw new IllegalStateException("ERROR REWRITING TRANSACTION BALANCE FILE: "
                    + acctId + transaction.typeCd() + transaction.catCd());
        }
    }

    private void updateAccount(AccountRecord account, BigDecimal amount) {
        BigDecimal cycleCredit = account.currCycCredit();
        BigDecimal cycleDebit = account.currCycDebit();
        if (amount.signum() >= 0) {
            cycleCredit = cycleCredit.add(amount);
        } else {
            cycleDebit = cycleDebit.add(amount);
        }
        if (!accounts.update(account.withBalances(account.currBal().add(amount), cycleCredit, cycleDebit))) {
            // COBOL sets reason 109 here and carries on: the transaction is still written and not rejected.
            log.warn("ACCOUNT RECORD NOT FOUND on rewrite of account {} (COBOL reason 109); posting continues",
                    account.id());
        }
    }
}
