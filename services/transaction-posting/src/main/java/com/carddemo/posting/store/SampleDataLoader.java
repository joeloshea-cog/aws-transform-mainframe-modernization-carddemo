package com.carddemo.posting.store;

import com.carddemo.posting.record.AccountRecord;
import com.carddemo.posting.record.CardXrefRecord;
import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.record.TranCatBalanceRecord;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.List;

/** Loads the account, cross-reference and category balance files (app/data/ASCII format) into their tables. */
@Component
public class SampleDataLoader {

    public record Counts(int accounts, int cardXrefs, int tranCatBalances) {
    }

    private final AccountRepository accounts;
    private final CardXrefRepository cardXrefs;
    private final TranCatBalanceRepository tranCatBalances;

    public SampleDataLoader(AccountRepository accounts, CardXrefRepository cardXrefs,
                            TranCatBalanceRepository tranCatBalances) {
        this.accounts = accounts;
        this.cardXrefs = cardXrefs;
        this.tranCatBalances = tranCatBalances;
    }

    /**
     * Replaces the contents of {@code account}, {@code card_xref} and {@code tran_cat_balance}.
     * Short lines are padded to the record length and carriage returns dropped.
     */
    @Transactional
    public Counts load(Path accountFile, Path cardXrefFile, Path tranCatBalanceFile) {
        List<String> accountLines = RecordFile.readPadded(accountFile, AccountRecord.LENGTH);
        List<String> xrefLines = RecordFile.readPadded(cardXrefFile, CardXrefRecord.LENGTH);
        List<String> balanceLines = RecordFile.readPadded(tranCatBalanceFile, TranCatBalanceRecord.LENGTH);

        accounts.deleteAll();
        cardXrefs.deleteAll();
        tranCatBalances.deleteAll();
        accountLines.forEach(line -> accounts.insert(AccountRecord.parse(line)));
        xrefLines.forEach(line -> cardXrefs.insert(CardXrefRecord.parse(line)));
        balanceLines.forEach(line -> tranCatBalances.insert(TranCatBalanceRecord.parse(line)));
        return new Counts(accountLines.size(), xrefLines.size(), balanceLines.size());
    }
}
