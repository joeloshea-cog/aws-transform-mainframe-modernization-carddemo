package com.carddemo.posting.run;

import org.springframework.boot.ApplicationArguments;

/**
 * One command of the jar, for example {@code post}. Any Spring bean of this type is found by name
 * by {@link CommandDispatcher}.
 */
public interface CliCommand {

    /** The first word on the command line. */
    String name();

    /**
     * @param args {@code --key=value} options and the other words; word 0 is the command name
     * @return the process exit code
     */
    int run(ApplicationArguments args) throws Exception;
}
