package com.carddemo.posting.run;

import org.springframework.boot.ApplicationArguments;
import org.springframework.stereotype.Component;

import java.nio.file.Path;

/**
 * {@code post --input=<file> [--rejects=<file>]}. Exit code 0, 4 if any transaction was rejected,
 * 16 if the run stopped on a failure.
 */
@Component
public class PostCommand implements CliCommand {

    private final PostingRunner runner;

    public PostCommand(PostingRunner runner) {
        this.runner = runner;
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
        return runner.run(input, Path.of(input), rejects == null ? null : Path.of(rejects), System.out)
                .returnCode();
    }
}
