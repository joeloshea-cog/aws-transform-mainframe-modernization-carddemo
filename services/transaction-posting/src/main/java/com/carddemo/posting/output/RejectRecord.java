package com.carddemo.posting.output;

import com.carddemo.posting.record.DailyTransactionRecord;

/**
 * The 430-character reject record of CBTRN02C (REJECT-RECORD): the 350 input characters, then
 * WS-VALIDATION-TRAILER, which is the reason code as PIC 9(04) and the description as PIC X(76).
 */
public final class RejectRecord {

    public static final int CODE_LENGTH = 4;
    public static final int DESCRIPTION_LENGTH = 76;
    public static final int LENGTH = DailyTransactionRecord.LENGTH + CODE_LENGTH + DESCRIPTION_LENGTH;

    private RejectRecord() {
    }

    /**
     * @param dailyRecord the input record; must be exactly 350 characters and is copied unchanged
     * @param reasonCode  0 to 9999
     * @param description left-aligned and space-padded to 76; a longer text is cut, as a COBOL MOVE does
     */
    public static String format(String dailyRecord, int reasonCode, String description) {
        if (dailyRecord == null || dailyRecord.length() != DailyTransactionRecord.LENGTH) {
            throw new IllegalArgumentException("A rejected record must be " + DailyTransactionRecord.LENGTH
                    + " characters but is " + (dailyRecord == null ? "null" : dailyRecord.length()));
        }
        if (reasonCode < 0 || reasonCode > 9999) {
            throw new IllegalArgumentException("Reason code " + reasonCode + " does not fit PIC 9(04)");
        }
        String text = description(description);
        return dailyRecord + String.format("%04d", reasonCode) + text
                + " ".repeat(DESCRIPTION_LENGTH - text.length());
    }

    /** The description as it fits the trailer: null becomes empty, more than 76 characters are cut. */
    static String description(String description) {
        if (description == null) {
            return "";
        }
        return description.length() > DESCRIPTION_LENGTH ? description.substring(0, DESCRIPTION_LENGTH) : description;
    }
}
