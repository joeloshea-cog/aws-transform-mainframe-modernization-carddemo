package com.carddemo.posting.validation;

import com.carddemo.posting.record.DailyTransactionRecord;

/** The CBTRN02C checks on one daily transaction (1500-VALIDATE-TRAN). Must not change any table. */
public interface TransactionValidator {

    ValidationResult validate(DailyTransactionRecord transaction);
}
