package com.carddemo.posting.record;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Line-per-record text files as found in app/data/ASCII. */
public final class RecordFile {

    /** One byte per character, so record bytes survive a read and write unchanged. */
    public static final Charset CHARSET = StandardCharsets.ISO_8859_1;

    private RecordFile() {
    }

    /**
     * Reads every line, drops a trailing carriage return and pads short lines with spaces to
     * {@code recordLength}. A longer line is an error.
     */
    public static List<String> readPadded(Path file, int recordLength) {
        List<String> records = new ArrayList<>();
        int lineNo = 0;
        for (String line : readLines(file)) {
            lineNo++;
            if (line.endsWith("\r")) {
                line = line.substring(0, line.length() - 1);
            }
            if (line.length() > recordLength) {
                throw new IllegalArgumentException(file + " line " + lineNo + " is " + line.length()
                        + " characters, longer than the record length " + recordLength);
            }
            records.add(line + " ".repeat(recordLength - line.length()));
        }
        return records;
    }

    /** Reads every line as is: no padding, carriage returns kept. */
    public static List<String> readLines(Path file) {
        try {
            return Files.readAllLines(file, CHARSET);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Writes one record per line, each ended by a line feed. */
    public static void write(Path file, List<String> records) {
        try {
            Files.write(file, records, CHARSET);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
