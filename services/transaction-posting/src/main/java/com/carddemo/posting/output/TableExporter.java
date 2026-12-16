package com.carddemo.posting.output;

import com.carddemo.posting.record.AccountRecord;
import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.record.TranCatBalanceRecord;
import com.carddemo.posting.record.TransactionRecord;
import com.carddemo.posting.store.AccountRepository;
import com.carddemo.posting.store.TranCatBalanceRepository;
import com.carddemo.posting.store.TransactionRepository;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Writes a table back in its copybook record format, one record per line, in key order: what a
 * sequential read of the COBOL indexed file gives.
 */
@Component
public class TableExporter {

    /** The exportable tables; each key is the first {@code keyLength} characters of the record. */
    public enum Table {
        ACCOUNTS("accounts", 11),
        TCATBAL("tcatbal", 17),
        TRANSACTIONS("transactions", 16);

        private final String word;
        private final int keyLength;

        Table(String word, int keyLength) {
            this.word = word;
            this.keyLength = keyLength;
        }

        /** The name used on the command line. */
        public String word() {
            return word;
        }

        /** The table for a command-line word, or null if there is none. */
        public static Table ofWord(String word) {
            return Stream.of(values()).filter(t -> t.word.equals(word)).findFirst().orElse(null);
        }
    }

    private final AccountRepository accounts;
    private final TranCatBalanceRepository tranCatBalances;
    private final TransactionRepository transactions;

    public TableExporter(AccountRepository accounts, TranCatBalanceRepository tranCatBalances,
                         TransactionRepository transactions) {
        this.accounts = accounts;
        this.tranCatBalances = tranCatBalances;
        this.transactions = transactions;
    }

    /** The table's records in copybook format, sorted by key. */
    public List<String> records(Table table) {
        Stream<String> records = switch (table) {
            case ACCOUNTS -> accounts.findAll().stream().map(AccountRecord::format);
            case TCATBAL -> tranCatBalances.findAll().stream().map(TranCatBalanceRecord::format);
            case TRANSACTIONS -> transactions.findAll().stream().map(TransactionRecord::format);
        };
        // Sorted here by character value, not left to the database, whose text collation may differ.
        return records.sorted(Comparator.comparing((String r) -> r.substring(0, table.keyLength))).toList();
    }

    /** Writes {@link #records} to a file, each record ended by a line feed, and returns the record count. */
    public int export(Table table, Path file) {
        List<String> records = records(table);
        RecordFile.write(file, records);
        return records.size();
    }
}
