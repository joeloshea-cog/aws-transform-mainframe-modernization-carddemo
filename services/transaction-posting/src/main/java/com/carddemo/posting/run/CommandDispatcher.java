package com.carddemo.posting.run;

import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

@Component
public class CommandDispatcher {

    /** Unknown command or bad arguments. */
    public static final int EXIT_USAGE = 2;
    /** A command threw; COBOL would abend. */
    public static final int EXIT_FAILURE = 16;

    private final List<CliCommand> commands;

    public CommandDispatcher(List<CliCommand> commands) {
        this.commands = commands;
    }

    public int dispatch(String... args) {
        String name = args.length == 0 ? "" : args[0];
        CliCommand command = commands.stream().filter(c -> c.name().equals(name)).findFirst().orElse(null);
        if (command == null) {
            System.err.println("Unknown command '" + name + "'. Commands: "
                    + commands.stream().map(CliCommand::name).sorted().collect(Collectors.joining(", ")));
            return EXIT_USAGE;
        }
        try {
            return command.run(new DefaultApplicationArguments(args));
        } catch (Exception e) {
            System.err.println(name + " failed: " + e);
            return EXIT_FAILURE;
        }
    }

    /** The single value of {@code --name=value}, or null when the option is absent. */
    public static String option(org.springframework.boot.ApplicationArguments args, String name) {
        List<String> values = args.getOptionValues(name);
        return values == null || values.isEmpty() ? null : values.get(0);
    }
}
