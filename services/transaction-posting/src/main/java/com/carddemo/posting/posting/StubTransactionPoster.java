package com.carddemo.posting.posting;

import com.carddemo.posting.record.DailyTransactionRecord;
import com.carddemo.posting.validation.ValidationResult;

/** Stub until S4: posts nothing. */
public class StubTransactionPoster implements TransactionPoster {

    @Override
    public void post(DailyTransactionRecord transaction, ValidationResult validation) {
    }
}
