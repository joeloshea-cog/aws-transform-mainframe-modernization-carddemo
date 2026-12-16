package com.carddemo.posting.run;

import com.carddemo.posting.output.RejectSink;
import com.carddemo.posting.posting.TransactionPoster;
import com.carddemo.posting.record.DailyTransactionRecord;
import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.store.PostingRunRepository;
import com.carddemo.posting.validation.TransactionValidator;
import com.carddemo.posting.validation.ValidationResult;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The CBTRN02C main loop: reads the daily transaction file in order, one record at a time, and
 * validates each record, then posts or rejects it. Each record is one database transaction.
 * A failure stops the run where COBOL would abend; records already done stay committed.
 */
@Component
public class PostingRunner {

    public static final int RC_OK = 0;
    /** At least one transaction was rejected, as CBTRN02C sets RETURN-CODE. */
    public static final int RC_REJECTS = 4;
    /** The run stopped on a failure; COBOL would abend with code 999. */
    public static final int RC_FAILED = CommandDispatcher.EXIT_FAILURE;

    private final TransactionValidator validator;
    private final TransactionPoster poster;
    private final RejectSink rejectSink;
    private final PostingRunRepository runs;
    private final TransactionTemplate perRecord;

    public PostingRunner(TransactionValidator validator, TransactionPoster poster, RejectSink rejectSink,
                         PostingRunRepository runs, PlatformTransactionManager transactionManager) {
        this.validator = validator;
        this.poster = poster;
        this.rejectSink = rejectSink;
        this.runs = runs;
        this.perRecord = new TransactionTemplate(transactionManager);
    }

    /**
     * Runs to the end of the file or to the first failure. Never throws for a failed run: the
     * result and the {@code posting_run} row carry {@link #RC_FAILED} and the counts reached.
     * Synchronized because each limit check depends on the postings before it.
     *
     * @param inputName  stored in {@code posting_run}
     * @param rejectFile null for no reject file
     * @param console    receives the CBTRN02C console lines
     */
    public synchronized RunResult run(String inputName, Path input, Path rejectFile, PrintStream console) {
        console.println("START OF EXECUTION OF PROGRAM CBTRN02C");
        long runId = runs.start(inputName);
        int processed = 0;
        int rejected = 0;
        String error = null;
        try (BufferedReader reader = open(input)) {
            rejectSink.open(runId, rejectFile);
            try {
                int lineNo = 0;
                String line;
                while ((line = read(reader)) != null) {
                    lineNo++;
                    if (line.length() != DailyTransactionRecord.LENGTH) {
                        throw new RunFailure("ERROR READING DALYTRAN FILE", "line " + lineNo + " is "
                                + line.length() + " characters, not " + DailyTransactionRecord.LENGTH);
                    }
                    DailyTransactionRecord transaction = DailyTransactionRecord.parse(line);
                    processed++;
                    if (!process(line, transaction)) {
                        rejected++;
                    }
                }
            } finally {
                rejectSink.close();
            }
        } catch (RunFailure e) {
            console.println(e.getMessage());
            error = e.getMessage() + ": " + e.detail;
        } catch (Exception e) {
            error = "record " + processed + ": " + e;
        }
        if (error != null) {
            console.println("ABENDING PROGRAM");
            System.err.println("post failed: " + error);
            runs.finish(runId, processed, rejected, RC_FAILED);
            return new RunResult(runId, processed, rejected, RC_FAILED, error);
        }
        int returnCode = rejected > 0 ? RC_REJECTS : RC_OK;
        runs.finish(runId, processed, rejected, returnCode);
        console.println("TRANSACTIONS PROCESSED :" + nineDigits(processed));
        console.println("TRANSACTIONS REJECTED  :" + nineDigits(rejected));
        console.println("END OF EXECUTION OF PROGRAM CBTRN02C");
        return new RunResult(runId, processed, rejected, returnCode, null);
    }

    /** @return true if posted, false if rejected */
    private boolean process(String line, DailyTransactionRecord transaction) {
        return Boolean.TRUE.equals(perRecord.execute(status -> {
            ValidationResult result = validator.validate(transaction);
            if (result.isValid()) {
                poster.post(transaction, result);
                return true;
            }
            rejectSink.reject(line, result.reasonCode(), result.description());
            return false;
        }));
    }

    private static BufferedReader open(Path input) {
        try {
            return Files.newBufferedReader(input, RecordFile.CHARSET);
        } catch (IOException e) {
            throw new RunFailure("ERROR OPENING DALYTRAN", e.toString());
        }
    }

    private static String read(BufferedReader reader) {
        try {
            return reader.readLine();
        } catch (IOException e) {
            throw new RunFailure("ERROR READING DALYTRAN FILE", e.toString());
        }
    }

    /** PIC 9(09) as DISPLAY shows it. */
    private static String nineDigits(int count) {
        return String.format("%09d", count);
    }

    private static final class RunFailure extends RuntimeException {
        final String detail;

        RunFailure(String cobolMessage, String detail) {
            super(cobolMessage);
            this.detail = detail;
        }
    }
}
