package com.carddemo.posting.output;

import com.carddemo.posting.run.CliCommand;
import com.carddemo.posting.run.CommandDispatcher;
import org.springframework.boot.ApplicationArguments;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.List;

/** {@code export accounts|tcatbal|transactions --output=<file>}: writes a table in copybook format. */
@Component
public class ExportCommand implements CliCommand {

    private final TableExporter exporter;

    public ExportCommand(TableExporter exporter) {
        this.exporter = exporter;
    }

    @Override
    public String name() {
        return "export";
    }

    @Override
    public int run(ApplicationArguments args) {
        List<String> words = args.getNonOptionArgs();
        TableExporter.Table table = words.size() == 2 ? TableExporter.Table.ofWord(words.get(1)) : null;
        String output = CommandDispatcher.option(args, "output");
        if (table == null || output == null) {
            System.err.println("Usage: export accounts|tcatbal|transactions --output=<file>");
            return CommandDispatcher.EXIT_USAGE;
        }
        int count = exporter.export(table, Path.of(output));
        System.out.println("EXPORTED " + table.word() + ":" + count);
        return 0;
    }
}
