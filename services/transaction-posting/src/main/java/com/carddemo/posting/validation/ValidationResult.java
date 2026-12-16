package com.carddemo.posting.validation;

import com.carddemo.posting.record.AccountRecord;
import com.carddemo.posting.record.CardXrefRecord;

/**
 * Outcome of validating one daily transaction. Reason code 0 means valid.
 * {@code xref} is null when the card was not found; {@code account} is null when it was not looked up or not found.
 */
public record ValidationResult(int reasonCode, String description, CardXrefRecord xref, AccountRecord account) {

    public static ValidationResult valid(CardXrefRecord xref, AccountRecord account) {
        return new ValidationResult(0, "", xref, account);
    }

    public static ValidationResult rejected(int reasonCode, String description, CardXrefRecord xref, AccountRecord account) {
        return new ValidationResult(reasonCode, description, xref, account);
    }

    public boolean isValid() {
        return reasonCode == 0;
    }
}
