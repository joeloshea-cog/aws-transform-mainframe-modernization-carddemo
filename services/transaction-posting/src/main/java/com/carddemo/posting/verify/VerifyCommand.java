package com.carddemo.posting.verify;

import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.run.CliCommand;
import com.carddemo.posting.run.CommandDispatcher;
import org.springframework.boot.ApplicationArguments;
import org.springframework.stereotype.Component;

import java.io.BufferedOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;

/**
 * {@code verify --input=<file> [--output=<file>]}: writes the CBTRN01C report to the output file,
 * or to standard output. Exit code 0, as in COBOL, whatever the lookups find.
 */
@Component
public class VerifyCommand implements CliCommand {

    private final VerifyReport report;

    public VerifyCommand(VerifyReport report) {
        this.report = report;
    }

    @Override
    public String name() {
        return "verify";
    }

    @Override
    public int run(ApplicationArguments args) throws IOException {
        String input = CommandDispatcher.option(args, "input");
        if (input == null) {
            System.err.println("Usage: verify --input=<daily transaction file> [--output=<report file>]");
            return CommandDispatcher.EXIT_USAGE;
        }
        String output = CommandDispatcher.option(args, "output");
        if (output == null) {
            PrintStream out = new PrintStream(System.out, false, RecordFile.CHARSET);
            try {
                report.write(Path.of(input), out);
            } finally {
                out.flush();
            }
        } else {
            try (PrintStream out = new PrintStream(
                    new BufferedOutputStream(new FileOutputStream(output)), false, RecordFile.CHARSET)) {
                report.write(Path.of(input), out);
                if (out.checkError()) {
                    throw new IOException("Could not write " + output);
                }
            }
        }
        return 0;
    }
}
