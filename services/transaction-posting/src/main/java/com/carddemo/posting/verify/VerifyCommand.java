package com.carddemo.posting.verify;

import com.carddemo.posting.run.CliCommand;
import com.carddemo.posting.run.CommandDispatcher;
import org.springframework.boot.ApplicationArguments;
import org.springframework.stereotype.Component;

/** Stub until S6: {@code verify --input=<file>} will write the CBTRN01C report. */
@Component
public class VerifyCommand implements CliCommand {

    @Override
    public String name() {
        return "verify";
    }

    @Override
    public int run(ApplicationArguments args) {
        System.err.println("verify is not implemented yet");
        return CommandDispatcher.EXIT_USAGE;
    }
}
