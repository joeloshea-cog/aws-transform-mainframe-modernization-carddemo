package com.carddemo.posting.run;

import com.carddemo.posting.store.SampleDataLoader;
import org.springframework.boot.ApplicationArguments;
import org.springframework.stereotype.Component;

import java.nio.file.Path;

/** {@code load --accounts=<acctdata> --xref=<cardxref> --tcatbal=<tcatbal>}: replaces the three tables. */
@Component
public class LoadCommand implements CliCommand {

    private final SampleDataLoader loader;

    public LoadCommand(SampleDataLoader loader) {
        this.loader = loader;
    }

    @Override
    public String name() {
        return "load";
    }

    @Override
    public int run(ApplicationArguments args) {
        String accounts = CommandDispatcher.option(args, "accounts");
        String xref = CommandDispatcher.option(args, "xref");
        String tcatbal = CommandDispatcher.option(args, "tcatbal");
        if (accounts == null || xref == null || tcatbal == null) {
            System.err.println("Usage: load --accounts=<file> --xref=<file> --tcatbal=<file>");
            return CommandDispatcher.EXIT_USAGE;
        }
        SampleDataLoader.Counts counts = loader.load(Path.of(accounts), Path.of(xref), Path.of(tcatbal));
        System.out.println("LOADED account:" + counts.accounts() + " card_xref:" + counts.cardXrefs()
                + " tran_cat_balance:" + counts.tranCatBalances());
        return 0;
    }
}
