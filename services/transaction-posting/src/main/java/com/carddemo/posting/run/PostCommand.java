package com.carddemo.posting.run;

import com.carddemo.posting.output.RejectSink;
import com.carddemo.posting.posting.TransactionPoster;
import com.carddemo.posting.record.DailyTransactionRecord;
import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.store.PostingRunRepository;
import com.carddemo.posting.validation.TransactionValidator;
import com.carddemo.posting.validation.ValidationResult;
import org.springframework.boot.ApplicationArguments;
import org.springframework.stereotype.Component;

import java.nio.file.Path;

/**
 * Stub until S2: {@code post --input=<file> [--rejects=<file>]}. Reads and parses every record and
 * passes it through the validator to the poster or the reject sink. No COBOL count lines, no
 * return code 4, no transaction per record, no error handling yet.
 */
@Component
public class PostCommand implements CliCommand {

    private final TransactionValidator validator;
    private final TransactionPoster poster;
    private final RejectSink rejectSink;
    private final PostingRunRepository runs;

    public PostCommand(TransactionValidator validator, TransactionPoster poster, RejectSink rejectSink,
                       PostingRunRepository runs) {
        this.validator = validator;
        this.poster = poster;
        this.rejectSink = rejectSink;
        this.runs = runs;
    }

    @Override
    public String name() {
        return "post";
    }

    @Override
    public int run(ApplicationArguments args) {
        String input = CommandDispatcher.option(args, "input");
        if (input == null) {
            System.err.println("Usage: post --input=<daily transaction file> [--rejects=<reject file>]");
            return CommandDispatcher.EXIT_USAGE;
        }
        String rejects = CommandDispatcher.option(args, "rejects");
        long runId = runs.start(input);
        int read = 0;
        int rejected = 0;
        rejectSink.open(runId, rejects == null ? null : Path.of(rejects));
        try {
            for (String line : RecordFile.readLines(Path.of(input))) {
                DailyTransactionRecord transaction = DailyTransactionRecord.parse(line);
                read++;
                ValidationResult result = validator.validate(transaction);
                if (result.isValid()) {
                    poster.post(transaction, result);
                } else {
                    rejected++;
                    rejectSink.reject(line, result.reasonCode(), result.description());
                }
            }
        } finally {
            rejectSink.close();
        }
        runs.finish(runId, read, rejected, 0);
        System.out.println("RECORDS READ :" + read);
        return 0;
    }
}
