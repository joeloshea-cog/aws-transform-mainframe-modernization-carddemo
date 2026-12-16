package com.carddemo.posting.validation;

import com.carddemo.posting.record.AccountRecord;
import com.carddemo.posting.record.CardXrefRecord;
import com.carddemo.posting.record.DailyTransactionRecord;
import com.carddemo.posting.store.AccountRepository;
import com.carddemo.posting.store.CardXrefRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/** S3 acceptance checks 1 to 5, against fakes of the two stores. */
class CobolTransactionValidatorTest {

    private static final String CARD = "4859452612877065";
    private static final String ACCT = "00000000001";
    private static final CardXrefRecord XREF = new CardXrefRecord(CARD, "000000001", ACCT, "");

    private final CardXrefRepository cardXrefs = mock(CardXrefRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final CobolTransactionValidator validator = new CobolTransactionValidator(cardXrefs, accounts);

    @BeforeEach
    void cardIsKnown() {
        when(cardXrefs.findByCardNum(anyString())).thenReturn(Optional.empty());
        when(cardXrefs.findByCardNum(CARD)).thenReturn(Optional.of(XREF));
        when(accounts.findById(anyString())).thenReturn(Optional.empty());
    }

    // Check 1

    @Test
    @Tag("REQ-F-016")
    @Tag("REQ-F-033")
    void cardNotInCardXrefIsCode100AndTheAccountIsNotLookedUp() {
        ValidationResult result = validator.validate(transaction("9999999999999999", "10.00", "2022-06-10"));

        assertThat(result.reasonCode()).isEqualTo(100);
        assertThat(result.description()).isEqualTo("INVALID CARD NUMBER FOUND");
        assertThat(result.isValid()).isFalse();
        assertThat(result.xref()).isNull();
        assertThat(result.account()).isNull();
        verify(cardXrefs).findByCardNum("9999999999999999");
        verifyNoInteractions(accounts);
    }

    // Check 2

    @Test
    @Tag("REQ-F-017")
    @Tag("REQ-F-034")
    void cardFoundButAccountMissingIsCode101() {
        ValidationResult result = validator.validate(transaction(CARD, "10.00", "2022-06-10"));

        assertThat(result.reasonCode()).isEqualTo(101);
        assertThat(result.description()).isEqualTo("ACCOUNT RECORD NOT FOUND");
        assertThat(result.xref()).isEqualTo(XREF);
        assertThat(result.account()).isNull();
        verify(accounts).findById(ACCT);
    }

    @Test
    @Tag("REQ-F-017")
    @Tag("REQ-F-034")
    void aValidTransactionReturnsTheCrossReferenceAndAccountItRead() {
        AccountRecord account = account("1000.00", "100.00", "0.00", "2025-05-20");
        when(accounts.findById(ACCT)).thenReturn(Optional.of(account));

        ValidationResult result = validator.validate(transaction(CARD, "10.00", "2022-06-10"));

        assertThat(result.isValid()).isTrue();
        assertThat(result.reasonCode()).isZero();
        assertThat(result.description()).isEmpty();
        assertThat(result.xref()).isEqualTo(XREF);
        assertThat(result.account()).isEqualTo(account);
        verify(cardXrefs).findByCardNum(CARD);
        verify(accounts).findById(ACCT);
        verifyNoMoreInteractions(cardXrefs, accounts);
    }

    // Check 3

    @Test
    @Tag("REQ-F-018")
    @Tag("REQ-F-035")
    void cycleCreditMinusCycleDebitPlusAmountOverTheLimitIsCode102() {
        // 600.00 - (-300.00) + 100.01 = 1000.01 > 1000.00
        when(accounts.findById(ACCT)).thenReturn(Optional.of(account("1000.00", "600.00", "-300.00", "2025-05-20")));

        ValidationResult result = validator.validate(transaction(CARD, "100.01", "2022-06-10"));

        assertThat(result.reasonCode()).isEqualTo(102);
        assertThat(result.description()).isEqualTo("OVERLIMIT TRANSACTION");
        assertThat(result.xref()).isEqualTo(XREF);
        assertThat(result.account()).isNotNull();
    }

    @Test
    @Tag("REQ-F-018")
    @Tag("REQ-F-035")
    void projectedBalanceEqualToTheLimitPasses() {
        // 600.00 - (-300.00) + 100.00 = 1000.00
        when(accounts.findById(ACCT)).thenReturn(Optional.of(account("1000.00", "600.00", "-300.00", "2025-05-20")));

        assertThat(validator.validate(transaction(CARD, "100.00", "2022-06-10")).isValid()).isTrue();
    }

    @Test
    @Tag("REQ-F-018")
    @Tag("REQ-F-035")
    void aNegativeAmountLowersTheProjectedBalance() {
        when(accounts.findById(ACCT)).thenReturn(Optional.of(account("1000.00", "1200.00", "0.00", "2025-05-20")));

        assertThat(validator.validate(transaction(CARD, "-200.00", "2022-06-10")).isValid()).isTrue();
        assertThat(validator.validate(transaction(CARD, "-199.99", "2022-06-10")).reasonCode()).isEqualTo(102);
    }

    @Test
    @Tag("REQ-F-018")
    @Tag("REQ-F-035")
    void theLimitCheckUsesCycleTotalsNotTheCurrentBalance() {
        AccountRecord account = new AccountRecord(ACCT, "Y", new BigDecimal("999999.00"), new BigDecimal("1000.00"),
                new BigDecimal("0.00"), "2014-11-20", "2025-05-20", "2025-05-20",
                new BigDecimal("0.00"), new BigDecimal("0.00"), "", "", "");
        when(accounts.findById(ACCT)).thenReturn(Optional.of(account));

        assertThat(validator.validate(transaction(CARD, "10.00", "2022-06-10")).isValid()).isTrue();
    }

    @Test
    @Tag("REQ-F-018")
    @Tag("REQ-F-035")
    void projectedBalanceKeepsOnlyNineDigitsBeforeTheDecimalPointAsWsTempBalDoes() {
        // plan section 6 item 11: 999,999,999.99 + 0.02 = 1,000,000,000.01 is held as 0.01
        when(accounts.findById(ACCT)).thenReturn(Optional.of(account("1000.00", "999999999.99", "0.00", "2025-05-20")));

        assertThat(validator.validate(transaction(CARD, "0.02", "2022-06-10")).isValid()).isTrue();
        assertThat(validator.validate(transaction(CARD, "0.00", "2022-06-10")).reasonCode()).isEqualTo(102);
    }

    // Check 4

    @Test
    @Tag("REQ-F-019")
    @Tag("REQ-F-036")
    void expiryDateBeforeTheOriginalTimestampDateIsCode103() {
        when(accounts.findById(ACCT)).thenReturn(Optional.of(account("1000.00", "0.00", "0.00", "2022-06-09")));

        ValidationResult result = validator.validate(transaction(CARD, "10.00", "2022-06-10"));

        assertThat(result.reasonCode()).isEqualTo(103);
        assertThat(result.description()).isEqualTo("TRANSACTION RECEIVED AFTER ACCT EXPIRATION");
        assertThat(result.xref()).isEqualTo(XREF);
        assertThat(result.account()).isNotNull();
    }

    @Test
    @Tag("REQ-F-019")
    @Tag("REQ-F-036")
    void expiryOnTheSameDayPassesWhateverTheTimeOfDay() {
        when(accounts.findById(ACCT)).thenReturn(Optional.of(account("1000.00", "0.00", "0.00", "2022-06-10")));

        DailyTransactionRecord lastSecond = transaction(CARD, "10.00", "2022-06-10");
        assertThat(lastSecond.origTs()).isEqualTo("2022-06-10 23:59:59.000000");
        assertThat(validator.validate(lastSecond).isValid()).isTrue();
    }

    @Test
    @Tag("REQ-F-019")
    @Tag("REQ-F-036")
    void theExpiryCheckIsATextComparisonOfTenCharacters() {
        // plan section 6 item 18: a blank expiry date sorts before any timestamp
        when(accounts.findById(ACCT)).thenReturn(Optional.of(account("1000.00", "0.00", "0.00", "")));
        assertThat(validator.validate(transaction(CARD, "10.00", "2022-06-10")).reasonCode()).isEqualTo(103);

        // not date-aware: "2022-6-10" is after "2022-06-10" as text
        when(accounts.findById(ACCT)).thenReturn(Optional.of(account("1000.00", "0.00", "0.00", "2022-6-10")));
        assertThat(validator.validate(transaction(CARD, "10.00", "2022-06-30")).isValid()).isTrue();
    }

    // Check 5

    @Test
    @Tag("REQ-F-018")
    @Tag("REQ-F-019")
    @Tag("REQ-F-035")
    @Tag("REQ-F-036")
    void overLimitAndExpiredTogetherIsCode103Not102() {
        when(accounts.findById(ACCT)).thenReturn(Optional.of(account("1000.00", "1000.00", "0.00", "2022-06-09")));

        ValidationResult result = validator.validate(transaction(CARD, "0.01", "2022-06-10"));

        assertThat(result.reasonCode()).isEqualTo(103);
        assertThat(result.description()).isEqualTo("TRANSACTION RECEIVED AFTER ACCT EXPIRATION");
    }

    private static AccountRecord account(String creditLimit, String cycCredit, String cycDebit, String expiry) {
        return new AccountRecord(ACCT, "Y", new BigDecimal("0.00"), new BigDecimal(creditLimit),
                new BigDecimal("0.00"), "2014-11-20", expiry, "2025-05-20",
                new BigDecimal(cycCredit), new BigDecimal(cycDebit), "", "", "");
    }

    private static DailyTransactionRecord transaction(String cardNum, String amount, String origDate) {
        return new DailyTransactionRecord("0000000000000001", "01", "0001", "POS TERM", "Purchase",
                new BigDecimal(amount), "800000000", "Merchant", "City", "12345", cardNum,
                origDate + " 23:59:59.000000", "", "");
    }
}
