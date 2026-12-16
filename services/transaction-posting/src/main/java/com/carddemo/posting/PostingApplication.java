package com.carddemo.posting;

import com.carddemo.posting.run.CommandDispatcher;
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.Map;

@SpringBootApplication
public class PostingApplication {

    /** Returned by {@link #run} when the web server was started instead of a command. */
    public static final int SERVER_STARTED = -1;

    public static void main(String[] args) {
        int code = run(args);
        if (code != SERVER_STARTED) {
            System.exit(code);
        }
    }

    /**
     * With a command as first argument (post, verify, load, ...) runs it without a web server
     * and returns its exit code. With no command, starts the REST service.
     */
    public static int run(String... args) {
        SpringApplication app = new SpringApplication(PostingApplication.class);
        boolean command = args.length > 0 && !args[0].startsWith("-");
        if (!command) {
            app.run(args);
            return SERVER_STARTED;
        }
        app.setWebApplicationType(WebApplicationType.NONE);
        app.setBannerMode(Banner.Mode.OFF);
        app.setDefaultProperties(Map.of("logging.level.root", "WARN"));
        try (ConfigurableApplicationContext context = app.run(args)) {
            return context.getBean(CommandDispatcher.class).dispatch(args);
        }
    }
}
