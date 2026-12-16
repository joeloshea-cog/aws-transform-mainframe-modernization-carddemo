package com.carddemo.posting.validation;

import com.carddemo.posting.SampleData;
import com.carddemo.posting.record.AccountRecord;
import com.carddemo.posting.record.CardXrefRecord;
import com.carddemo.posting.record.DailyTransactionRecord;
import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.record.TranCatBalanceRecord;
import com.carddemo.posting.store.AccountRepository;
import com.carddemo.posting.store.CardXrefRepository;
import com.carddemo.posting.store.SampleDataLoader;
import com.carddemo.posting.store.TranCatBalanceRepository;
import com.carddemo.posting.store.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** S3 acceptance check 6: the real validator on the loaded sample tables, with no posting applied. */
@SpringBootTest
@Tag("REQ-F-016")
@Tag("REQ-F-017")
@Tag("REQ-F-018")
@Tag("REQ-F-019")
@Tag("REQ-F-033")
@Tag("REQ-F-034")
@Tag("REQ-F-035")
@Tag("REQ-F-036")
class SampleDataValidationTest {

    @Autowired TransactionValidator validator;
    @Autowired SampleDataLoader loader;
    @Autowired AccountRepository accounts;
    @Autowired CardXrefRepository cardXrefs;
    @Autowired TranCatBalanceRepository tranCatBalances;
    @Autowired TransactionRepository transactions;

    private List<DailyTransactionRecord> daily;

    @BeforeEach
    void load() {
        transactions.deleteAll();
        loader.load(SampleData.ACCOUNTS, SampleData.CARD_XREF, SampleData.TRAN_CAT_BALANCES);
        daily = RecordFile.readLines(SampleData.DAILY_TRANSACTIONS).stream()
                .map(DailyTransactionRecord::parse)
                .toList();
    }

    @Test
    void theApplicationUsesTheCobolValidatorInPlaceOfTheStub() {
        assertThat(validator).isInstanceOf(CobolTransactionValidator.class);
    }

    @Test
    void theFirstSampleTransactionPasses() {
        DailyTransactionRecord first = daily.get(0);
        assertThat(first.id()).isEqualTo("0000000000683580");
        assertThat(first.amount()).isEqualTo(new BigDecimal("504.77"));

        ValidationResult result = validator.validate(first);

        assertThat(result.isValid()).isTrue();
        assertThat(result.reasonCode()).isZero();
        assertThat(result.xref()).isEqualTo(cardXrefs.findByCardNum(first.cardNum()).orElseThrow());
        assertThat(result.account()).isEqualTo(accounts.findById(result.xref().acctId()).orElseThrow());
    }

    @Test
    void everySampleTransactionValidatesWithoutErrorAndFindsItsCardAndAccount() {
        assertThat(daily).hasSize(300);
        for (DailyTransactionRecord transaction : daily) {
            ValidationResult result = validator.validate(transaction);

            assertThat(result.reasonCode()).as(transaction.id()).isIn(0, 102, 103);
            assertThat(result.isValid()).as(transaction.id()).isEqualTo(result.reasonCode() == 0);
            assertThat(result.xref()).as(transaction.id()).isNotNull();
            assertThat(result.xref().cardNum()).isEqualTo(transaction.cardNum());
            assertThat(result.account()).as(transaction.id()).isNotNull();
            assertThat(result.account().id()).isEqualTo(result.xref().acctId());
        }
    }

    @Test
    void validatingChangesNoTable() {
        List<AccountRecord> accountsBefore = accounts.findAll();
        List<CardXrefRecord> xrefsBefore = cardXrefs.findAll();
        List<TranCatBalanceRecord> balancesBefore = tranCatBalances.findAll();

        daily.forEach(validator::validate);

        assertThat(accounts.findAll()).isEqualTo(accountsBefore);
        assertThat(cardXrefs.findAll()).isEqualTo(xrefsBefore);
        assertThat(tranCatBalances.findAll()).isEqualTo(balancesBefore);
        assertThat(transactions.count()).isZero();
    }
}
