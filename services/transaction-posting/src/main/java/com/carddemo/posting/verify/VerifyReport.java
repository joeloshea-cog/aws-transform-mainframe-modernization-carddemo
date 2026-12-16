package com.carddemo.posting.verify;

import com.carddemo.posting.record.CardXrefRecord;
import com.carddemo.posting.record.DailyTransactionRecord;
import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.store.AccountRepository;
import com.carddemo.posting.store.CardXrefRepository;
import org.springframework.stereotype.Component;

import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * The CBTRN01C report: every daily transaction record followed by the result of looking up its
 * card in {@code card_xref} and that card's account in {@code account}. Reads only.
 *
 * <p>Like the COBOL loop, it runs the lookup once more after end of file, on the fields left by
 * the last record (docs/plan.md section 6, item 9).
 */
@Component
public class VerifyReport {

    static final String START = "START OF EXECUTION OF PROGRAM CBTRN01C";
    static final String END = "END OF EXECUTION OF PROGRAM CBTRN01C";

    private static final int ID_LENGTH = 16;
    /** DALYTRAN-CARD-NUM: 16 characters after the 262 characters of the fields before it. */
    private static final int CARD_NUM_OFFSET = 262;
    private static final int CARD_NUM_LENGTH = 16;

    private final CardXrefRepository cardXrefs;
    private final AccountRepository accounts;

    public VerifyReport(CardXrefRepository cardXrefs, AccountRepository accounts) {
        this.cardXrefs = cardXrefs;
        this.accounts = accounts;
    }

    /**
     * Writes the report for the daily transaction file {@code input}, one line feed after each line.
     * A missing file or a line that is not 350 characters stops the report with an exception,
     * where COBOL abends; the lines before it are already written.
     */
    public void write(Path input, PrintStream out) {
        line(out, START);
        List<String> records;
        try {
            records = RecordFile.readLines(input);
        } catch (UncheckedIOException e) {
            line(out, "ERROR OPENING DAILY TRANSACTION FILE");
            throw e;
        }

        // DALYTRAN-RECORD before the first read: spaces.
        String transactionId = " ".repeat(ID_LENGTH);
        String cardNum = " ".repeat(CARD_NUM_LENGTH);
        int recordNo = 0;
        for (String record : records) {
            recordNo++;
            if (record.length() != DailyTransactionRecord.LENGTH) {
                line(out, "ERROR READING DAILY TRANSACTION FILE");
                throw new IllegalArgumentException(input + " record " + recordNo + " must be "
                        + DailyTransactionRecord.LENGTH + " characters, got " + record.length());
            }
            line(out, record);
            transactionId = record.substring(0, ID_LENGTH);
            cardNum = record.substring(CARD_NUM_OFFSET, CARD_NUM_OFFSET + CARD_NUM_LENGTH);
            lookup(out, transactionId, cardNum);
        }
        lookup(out, transactionId, cardNum);
        line(out, END);
    }

    private void lookup(PrintStream out, String transactionId, String cardNum) {
        Optional<CardXrefRecord> found = cardXrefs.findByCardNum(cardNum.stripTrailing());
        if (found.isEmpty()) {
            line(out, "INVALID CARD NUMBER FOR XREF");
            line(out, "CARD NUMBER " + cardNum + " COULD NOT BE VERIFIED. SKIPPING TRANSACTION ID-"
                    + transactionId);
            return;
        }
        // The stored fields at their copybook widths: card number 16, customer id 9, account id 11.
        String xref = found.get().format();
        String xrefCardNum = xref.substring(0, 16);
        String custId = xref.substring(16, 25);
        String acctId = xref.substring(25, 36);
        line(out, "SUCCESSFUL READ OF XREF");
        line(out, "CARD NUMBER: " + xrefCardNum);
        line(out, "ACCOUNT ID : " + acctId);
        line(out, "CUSTOMER ID: " + custId);

        if (accounts.findById(found.get().acctId()).isPresent()) {
            line(out, "SUCCESSFUL READ OF ACCOUNT FILE");
        } else {
            line(out, "INVALID ACCOUNT NUMBER FOUND");
            line(out, "ACCOUNT " + acctId + " NOT FOUND");
        }
    }

    private static void line(PrintStream out, String text) {
        out.print(text);
        out.print('\n');
    }
}
