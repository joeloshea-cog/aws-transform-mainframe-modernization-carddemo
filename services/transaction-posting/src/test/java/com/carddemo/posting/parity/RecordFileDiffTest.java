package com.carddemo.posting.parity;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** S7 check 5: a one-byte difference fails with the file, the record number and the column. */
class RecordFileDiffTest {

    private static final Path REJECTS = Path.of(System.getProperty("carddemo.repoDir", "../.."))
            .resolve("parity/expected/sample/dalyrejs.txt");

    @Test
    void identicalFilesHaveNoDifference() {
        byte[] file = RecordFileDiff.read(REJECTS);

        assertThat(RecordFileDiff.firstDifference("dalyrejs.txt", file, file.clone())).isEmpty();
    }

    @Test
    void aOneByteDifferenceFailsWithTheFileRecordNumberAndColumn() {
        byte[] cobol = RecordFileDiff.read(REJECTS);
        byte[] java = cobol.clone();
        int record = 17;
        int column = 354;
        int at = (record - 1) * 431 + column - 1;
        assertThat((char) java[at]).isEqualTo('2');
        java[at] = '3';

        assertThatThrownBy(() -> RecordFileDiff.assertIdentical("sample/dalyrejs.txt", cobol, java))
                .isInstanceOf(AssertionError.class)
                .hasMessage("sample/dalyrejs.txt: record 17, column 354: COBOL has '2', Java has '3'");
    }

    @Test
    void aMissingRecordAShortRecordAndAMissingLastLineFeedAreDifferences() {
        byte[] cobol = "AAAA\nBBBB\n".getBytes();

        assertThat(RecordFileDiff.firstDifference("f", cobol, "AAAA\n".getBytes()))
                .contains("f: record 2, column 1: COBOL has 2 records, Java has 1");
        assertThat(RecordFileDiff.firstDifference("f", cobol, "AAAA\nBBB\n".getBytes()))
                .contains("f: record 2, column 4: COBOL record is 4 bytes, Java record is 3");
        assertThat(RecordFileDiff.firstDifference("f", cobol, "AAAA\nBBBB".getBytes()))
                .contains("f: record 2: the last record ends with a line feed in only one file");
    }

    @Test
    void blankingCoversBytes305To330OfEachRecordAndNothingElse() {
        byte[] file = ("x".repeat(350) + "\n" + "y".repeat(350) + "\n").getBytes();

        String blanked = new String(RecordFileDiff.blankTimestamps(file));

        String expected = "x".repeat(304) + " ".repeat(26) + "x".repeat(20) + "\n"
                + "y".repeat(304) + " ".repeat(26) + "y".repeat(20) + "\n";
        assertThat(blanked).isEqualTo(expected);
    }
}
