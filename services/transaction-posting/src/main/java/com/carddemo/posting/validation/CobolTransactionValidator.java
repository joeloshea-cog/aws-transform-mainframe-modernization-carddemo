package com.carddemo.posting.validation;

import com.carddemo.posting.record.AccountRecord;
import com.carddemo.posting.record.CardXrefRecord;
import com.carddemo.posting.record.DailyTransactionRecord;
import com.carddemo.posting.store.AccountRepository;
import com.carddemo.posting.store.CardXrefRepository;
import org.springframework.context.annotation.Fallback;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * CBTRN02C 1500-VALIDATE-TRAN, 1500-A-LOOKUP-XREF and 1500-B-LOOKUP-ACCT. Reads only.
 *
 * <p>{@code @Fallback}: any other {@link TransactionValidator} bean (a test fake) takes its place.
 */
@Component
@Fallback
public class CobolTransactionValidator implements TransactionValidator {

    public static final int INVALID_CARD = 100;
    public static final int ACCOUNT_NOT_FOUND = 101;
    public static final int OVERLIMIT = 102;
    public static final int EXPIRED = 103;

    public static final String INVALID_CARD_TEXT = "INVALID CARD NUMBER FOUND";
    public static final String ACCOUNT_NOT_FOUND_TEXT = "ACCOUNT RECORD NOT FOUND";
    public static final String OVERLIMIT_TEXT = "OVERLIMIT TRANSACTION";
    public static final String EXPIRED_TEXT = "TRANSACTION RECEIVED AFTER ACCT EXPIRATION";

    /** WS-TEMP-BAL is PIC S9(09)V99: digits above the ninth before the decimal point are lost. */
    private static final BigDecimal TEMP_BAL_MODULUS = new BigDecimal("1000000000");

    private static final int DATE_LENGTH = 10;

    private final CardXrefRepository cardXrefs;
    private final AccountRepository accounts;

    public CobolTransactionValidator(CardXrefRepository cardXrefs, AccountRepository accounts) {
        this.cardXrefs = cardXrefs;
        this.accounts = accounts;
    }

    @Override
    public ValidationResult validate(DailyTransactionRecord transaction) {
        Optional<CardXrefRecord> xref = cardXrefs.findByCardNum(transaction.cardNum());
        if (xref.isEmpty()) {
            return ValidationResult.rejected(INVALID_CARD, INVALID_CARD_TEXT, null, null);
        }
        Optional<AccountRecord> found = accounts.findById(xref.get().acctId());
        if (found.isEmpty()) {
            return ValidationResult.rejected(ACCOUNT_NOT_FOUND, ACCOUNT_NOT_FOUND_TEXT, xref.get(), null);
        }
        AccountRecord account = found.get();

        // Both checks always run; the expiry result overwrites the limit result.
        int reasonCode = 0;
        String description = "";
        if (account.creditLimit().compareTo(projectedBalance(account, transaction.amount())) < 0) {
            reasonCode = OVERLIMIT;
            description = OVERLIMIT_TEXT;
        }
        if (dateField(account.expirationDate()).compareTo(dateField(transaction.origTs())) < 0) {
            reasonCode = EXPIRED;
            description = EXPIRED_TEXT;
        }
        return new ValidationResult(reasonCode, description, xref.get(), account);
    }

    /** Cycle credit minus cycle debit plus amount, as stored in WS-TEMP-BAL. */
    static BigDecimal projectedBalance(AccountRecord account, BigDecimal amount) {
        return account.currCycCredit()
                .subtract(account.currCycDebit())
                .add(amount)
                .remainder(TEMP_BAL_MODULUS);
    }

    /** A PIC X(10) operand: the first 10 characters, space-padded. Compared as text, not as a date. */
    private static String dateField(String value) {
        String padded = value + " ".repeat(DATE_LENGTH);
        return padded.substring(0, DATE_LENGTH);
    }
}
