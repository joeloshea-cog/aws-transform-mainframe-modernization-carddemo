package com.carddemo.posting.validation;

import com.carddemo.posting.record.DailyTransactionRecord;

/** Stub until S3: accepts every transaction and looks nothing up. */
public class StubTransactionValidator implements TransactionValidator {

    @Override
    public ValidationResult validate(DailyTransactionRecord transaction) {
        return ValidationResult.valid(null, null);
    }
}
