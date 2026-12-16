package com.carddemo.posting.posting;

import com.carddemo.posting.record.AccountRecord;
import com.carddemo.posting.record.CardXrefRecord;
import com.carddemo.posting.record.DailyTransactionRecord;
import com.carddemo.posting.record.TranCatBalanceRecord;
import com.carddemo.posting.record.TransactionRecord;
import com.carddemo.posting.store.AccountRepository;
import com.carddemo.posting.store.TranCatBalanceRepository;
import com.carddemo.posting.store.TransactionRepository;
import com.carddemo.posting.validation.ValidationResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** S4 check 4 and the timestamp format, against mocked repositories. */
class DatabaseTransactionPosterOrderTest {

    static final CardXrefRecord XREF = new CardXrefRecord("4000000000000001", "000000001", "00000000001", "");
    static final AccountRecord ACCOUNT = new AccountRecord("00000000001", "Y", new BigDecimal("100.00"),
            new BigDecimal("2000.00"), new BigDecimal("500.00"), "2020-01-01", "2030-01-01", "2025-01-01",
            new BigDecimal("0.00"), new BigDecimal("0.00"), "12345", "", "");
    static final DailyTransactionRecord TRANSACTION = new DailyTransactionRecord("0000000000000001", "01", "0001",
            "POS TERM", "Purchase", new BigDecimal("50.00"), "800000000", "Merchant", "City", "12345",
            "4000000000000001", "2022-06-10 19:27:53.000000", "", "");

    TranCatBalanceRepository tranCatBalances = mock(TranCatBalanceRepository.class);
    AccountRepository accounts = mock(AccountRepository.class);
    TransactionRepository transactions = mock(TransactionRepository.class);
    DatabaseTransactionPoster poster = new DatabaseTransactionPoster(tranCatBalances, accounts, transactions,
            () -> LocalDateTime.of(2026, 1, 2, 3, 4, 5, 678_900_000));

    @BeforeEach
    void accountRewriteSucceeds() {
        when(accounts.update(any())).thenReturn(true);
    }

    @Test
    @Tag("REQ-F-021")
    @Tag("REQ-F-038")
    void writesCategoryBalanceThenAccountThenTransactionWhenTheCategoryBalanceIsCreated() {
        when(tranCatBalances.find("00000000001", "01", "0001")).thenReturn(Optional.empty());

        poster.post(TRANSACTION, ValidationResult.valid(XREF, ACCOUNT));

        InOrder order = inOrder(tranCatBalances, accounts, transactions);
        order.verify(tranCatBalances).find("00000000001", "01", "0001");
        order.verify(tranCatBalances).insert(any(TranCatBalanceRecord.class));
        order.verify(accounts).update(any(AccountRecord.class));
        order.verify(transactions).insert(any(TransactionRecord.class));
        order.verifyNoMoreInteractions();
    }

    @Test
    @Tag("REQ-F-021")
    @Tag("REQ-F-038")
    void writesCategoryBalanceThenAccountThenTransactionWhenTheCategoryBalanceExists() {
        when(tranCatBalances.find("00000000001", "01", "0001")).thenReturn(Optional.of(
                new TranCatBalanceRecord("00000000001", "01", "0001", new BigDecimal("10.00"), "")));
        when(tranCatBalances.update(any())).thenReturn(true);

        poster.post(TRANSACTION, ValidationResult.valid(XREF, ACCOUNT));

        InOrder order = inOrder(tranCatBalances, accounts, transactions);
        order.verify(tranCatBalances).find("00000000001", "01", "0001");
        order.verify(tranCatBalances).update(any(TranCatBalanceRecord.class));
        order.verify(accounts).update(any(AccountRecord.class));
        order.verify(transactions).insert(any(TransactionRecord.class));
        order.verifyNoMoreInteractions();
    }

    @Test
    @Tag("REQ-F-043")
    void timestampHasHundredthsOfASecondThenFourZeros() {
        assertThat(DatabaseTransactionPoster.db2Timestamp(LocalDateTime.of(2026, 1, 2, 3, 4, 5, 678_900_000)))
                .isEqualTo("2026-01-02-03.04.05.670000");
        assertThat(DatabaseTransactionPoster.db2Timestamp(LocalDateTime.of(2026, 12, 31, 23, 59, 59, 9_999_999)))
                .isEqualTo("2026-12-31-23.59.59.000000");
        assertThat(DatabaseTransactionPoster.db2Timestamp(LocalDateTime.of(2026, 12, 31, 23, 59, 59, 999_999_999)))
                .isEqualTo("2026-12-31-23.59.59.990000");
    }

    @Test
    void aRejectedResultOrOneWithoutCrossReferenceOrAccountIsRefusedBeforeAnyWrite() {
        assertThatThrownBy(() -> poster.post(TRANSACTION,
                ValidationResult.rejected(102, "OVERLIMIT TRANSACTION", XREF, ACCOUNT)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> poster.post(TRANSACTION, ValidationResult.valid(null, ACCOUNT)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> poster.post(TRANSACTION, ValidationResult.valid(XREF, null)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(tranCatBalances, accounts, transactions);
    }
}
