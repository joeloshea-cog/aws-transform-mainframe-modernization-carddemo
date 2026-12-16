package com.carddemo.posting.record;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class ZonedDecimalTest {

    @Test
    void readsThePlanExample() {
        assertThat(ZonedDecimal.decode("0000005047G", 2)).isEqualTo(new BigDecimal("504.77"));
    }

    @Test
    void positiveSignCharactersAreZeroToNine() {
        String signs = "{ABCDEFGHI";
        for (int digit = 0; digit <= 9; digit++) {
            assertThat(ZonedDecimal.decode("0000000001" + signs.charAt(digit), 2))
                    .isEqualTo(new BigDecimal("0.1" + digit));
            assertThat(ZonedDecimal.decode("0" + signs.charAt(digit), 0)).isEqualTo(new BigDecimal(digit));
        }
    }

    @Test
    void negativeSignCharactersAreMinusZeroToMinusNine() {
        String signs = "}JKLMNOPQR";
        for (int digit = 0; digit <= 9; digit++) {
            assertThat(ZonedDecimal.decode("0000000001" + signs.charAt(digit), 2))
                    .isEqualTo(new BigDecimal("-0.1" + digit));
            assertThat(ZonedDecimal.decode("0" + signs.charAt(digit), 0)).isEqualTo(new BigDecimal(-digit));
        }
    }

    @Test
    void writesBackWhatItRead() {
        for (String field : new String[]{"0000005047G", "0000009190}", "0000000000{", "9999999999R", "0000000001J"}) {
            assertThat(ZonedDecimal.encode(ZonedDecimal.decode(field, 2), 11, 2)).isEqualTo(field);
        }
        assertThat(ZonedDecimal.encode(new BigDecimal("194"), 12, 2)).isEqualTo("00000001940{");
        assertThat(ZonedDecimal.encode(new BigDecimal("-20.5"), 11, 2)).isEqualTo("0000000205}");
    }

    @Test
    void unsignedLastDigitReadsAsPositive() {
        assertThat(ZonedDecimal.decode("00000050477", 2)).isEqualTo(new BigDecimal("504.77"));
    }

    @Test
    void rejectsBadInput() {
        assertThatIllegalArgumentException().isThrownBy(() -> ZonedDecimal.decode("00000X5047G", 2));
        assertThatIllegalArgumentException().isThrownBy(() -> ZonedDecimal.decode("0000005047S", 2));
        assertThatIllegalArgumentException().isThrownBy(() -> ZonedDecimal.decode("          ", 2));
        assertThatIllegalArgumentException().isThrownBy(() -> ZonedDecimal.encode(new BigDecimal("1000000000.00"), 11, 2));
    }
}
