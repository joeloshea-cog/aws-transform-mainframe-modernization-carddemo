package com.carddemo.posting.parity;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Byte comparison of two files of line-feed-ended records. The first difference is reported with
 * the file, the record number and the column, both counted from 1.
 */
final class RecordFileDiff {

    /** The processing timestamp of a transaction record: bytes 305 to 330, as parity/blank-timestamp.sh. */
    static final int TIMESTAMP_FROM = 305;
    static final int TIMESTAMP_TO = 330;

    private RecordFileDiff() {
    }

    /** Empty if the files are identical, otherwise a description of the first difference. */
    static Optional<String> firstDifference(String name, byte[] expected, byte[] actual) {
        List<byte[]> want = records(expected);
        List<byte[]> got = records(actual);
        for (int r = 0; r < Math.min(want.size(), got.size()); r++) {
            byte[] w = want.get(r);
            byte[] g = got.get(r);
            for (int c = 0; c < Math.min(w.length, g.length); c++) {
                if (w[c] != g[c]) {
                    return Optional.of(String.format("%s: record %d, column %d: COBOL has %s, Java has %s",
                            name, r + 1, c + 1, show(w[c]), show(g[c])));
                }
            }
            if (w.length != g.length) {
                return Optional.of(String.format("%s: record %d, column %d: COBOL record is %d bytes, Java record is %d",
                        name, r + 1, Math.min(w.length, g.length) + 1, w.length, g.length));
            }
        }
        if (want.size() != got.size()) {
            return Optional.of(String.format("%s: record %d, column 1: COBOL has %d records, Java has %d",
                    name, Math.min(want.size(), got.size()) + 1, want.size(), got.size()));
        }
        if (expected.length != actual.length) {
            return Optional.of(String.format("%s: record %d: the last record ends with a line feed in only one file",
                    name, want.size()));
        }
        return Optional.empty();
    }

    static void assertIdentical(String name, Path expected, Path actual) {
        assertIdentical(name, read(expected), read(actual));
    }

    static void assertIdentical(String name, byte[] expected, byte[] actual) {
        firstDifference(name, expected, actual).ifPresent(difference -> {
            throw new AssertionError(difference);
        });
    }

    /** A copy with bytes 305 to 330 of every record that long replaced by spaces. */
    static byte[] blankTimestamps(byte[] file) {
        byte[] copy = file.clone();
        int start = 0;
        for (int i = 0; i <= copy.length; i++) {
            if (i == copy.length || copy[i] == '\n') {
                if (i - start >= TIMESTAMP_TO) {
                    for (int c = start + TIMESTAMP_FROM - 1; c < start + TIMESTAMP_TO; c++) {
                        copy[c] = ' ';
                    }
                }
                start = i + 1;
            }
        }
        return copy;
    }

    static byte[] read(Path file) {
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The records without their line feeds; a last record with no line feed still counts. */
    static List<byte[]> records(byte[] file) {
        List<byte[]> records = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < file.length; i++) {
            if (file[i] == '\n') {
                records.add(java.util.Arrays.copyOfRange(file, start, i));
                start = i + 1;
            }
        }
        if (start < file.length) {
            records.add(java.util.Arrays.copyOfRange(file, start, file.length));
        }
        return records;
    }

    private static String show(byte b) {
        return b >= 0x20 && b < 0x7f
                ? "'" + new String(new byte[] {b}, StandardCharsets.ISO_8859_1) + "'"
                : String.format("0x%02X", b & 0xff);
    }
}
