package com.carddemo.posting.posting;

import com.carddemo.posting.record.DailyTransactionRecord;
import com.carddemo.posting.validation.ValidationResult;

/**
 * Posts one valid daily transaction (CBTRN02C 2000-POST-TRANSACTION): category balance, account,
 * transaction record. The caller owns the database transaction; a failure is thrown.
 */
public interface TransactionPoster {

    /** @param validation the valid result for this transaction, carrying its cross-reference and account */
    void post(DailyTransactionRecord transaction, ValidationResult validation);
}
