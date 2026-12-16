package com.carddemo.posting.output;

import com.carddemo.posting.SampleData;
import com.carddemo.posting.record.RecordFile;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** S5 check 1: the 430-character reject record. */
@Tag("REQ-F-020")
@Tag("REQ-F-037")
class RejectRecordTest {

    private static final String INPUT = RecordFile.readLines(SampleData.DAILY_TRANSACTIONS).get(0);

    @Test
    void aRejectRecordIs430CharactersInputThenFourDigitCodeThenDescriptionPaddedTo76() {
        String record = RejectRecord.format(INPUT, 102, "OVERLIMIT TRANSACTION");

        assertThat(INPUT).hasSize(350);
        assertThat(record).hasSize(430);
        assertThat(record.substring(0, 350)).isEqualTo(INPUT);
        assertThat(record.substring(350, 354)).isEqualTo("0102");
        assertThat(record.substring(354)).isEqualTo("OVERLIMIT TRANSACTION" + " ".repeat(55)).hasSize(76);
    }

    @Test
    void theInputCharactersAreCopiedEvenWhenTheyWouldNotSurviveParsing() {
        // Negative zero amount and a non-blank filler: copied as they are, never re-formatted.
        String odd = INPUT.substring(0, 132) + "0000000000}" + INPUT.substring(143, 330) + "x".repeat(20);

        assertThat(RejectRecord.format(odd, 100, "INVALID CARD NUMBER FOUND")).startsWith(odd)
                .endsWith("0100INVALID CARD NUMBER FOUND" + " ".repeat(51));
    }

    @Test
    void theLongestCobolDescriptionAndEveryCodeWidthFit() {
        assertThat(RejectRecord.format(INPUT, 103, "TRANSACTION RECEIVED AFTER ACCT EXPIRATION").substring(350))
                .isEqualTo("0103TRANSACTION RECEIVED AFTER ACCT EXPIRATION" + " ".repeat(34));
        assertThat(RejectRecord.format(INPUT, 7, "X").substring(350, 355)).isEqualTo("0007X");
        assertThat(RejectRecord.format(INPUT, 9999, null).substring(350)).isEqualTo("9999" + " ".repeat(76));
    }

    @Test
    void aDescriptionLongerThan76IsCutAsACobolMoveWould() {
        String record = RejectRecord.format(INPUT, 102, "A".repeat(76) + "B");

        assertThat(record).hasSize(430).endsWith("0102" + "A".repeat(76));
    }

    @Test
    void aRecordThatIsNot350CharactersOrACodeOverFourDigitsIsRefused() {
        assertThatThrownBy(() -> RejectRecord.format(INPUT.substring(1), 102, "X"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("349");
        assertThatThrownBy(() -> RejectRecord.format(INPUT + " ", 102, "X"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RejectRecord.format(null, 102, "X")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RejectRecord.format(INPUT, 10000, "X")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RejectRecord.format(INPUT, -1, "X")).isInstanceOf(IllegalArgumentException.class);
    }
}
