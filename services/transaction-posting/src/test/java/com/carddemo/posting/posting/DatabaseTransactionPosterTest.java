package com.carddemo.posting.posting;

import com.carddemo.posting.SampleData;
import com.carddemo.posting.record.AccountRecord;
import com.carddemo.posting.record.CardXrefRecord;
import com.carddemo.posting.record.DailyTransactionRecord;
import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.record.TranCatBalanceRecord;
import com.carddemo.posting.record.TransactionRecord;
import com.carddemo.posting.store.AccountRepository;
import com.carddemo.posting.store.CardXrefRepository;
import com.carddemo.posting.store.SampleDataLoader;
import com.carddemo.posting.store.TranCatBalanceRepository;
import com.carddemo.posting.store.TransactionRepository;
import com.carddemo.posting.validation.ValidationResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** S4 checks 1, 2, 3, 5 and 6, against the loaded sample tables. The validator is a fake that only looks up. */
@SpringBootTest
@Import(DatabaseTransactionPosterTest.FixedClock.class)
@ExtendWith(OutputCaptureExtension.class)
class DatabaseTransactionPosterTest {

    static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 2, 3, 4, 5, 670_000_000);
    static final String NOW_TS = "2026-01-02-03.04.05.670000";
    static final Path S1_REJECTS = Path.of("src/test/resources/parity/expected/sample/dalyrejs.txt");

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock fixedClock() {
            return () -> NOW;
        }
    }

    @Autowired TransactionPoster poster;
    @Autowired SampleDataLoader loader;
    @Autowired AccountRepository accounts;
    @Autowired CardXrefRepository cardXrefs;
    @Autowired TranCatBalanceRepository tranCatBalances;
    @Autowired TransactionRepository transactions;
    @Autowired TransactionTemplate inTransaction;

    List<String> dailyLines;
    DailyTransactionRecord first;

    @BeforeEach
    void load() {
        transactions.deleteAll();
        loader.load(SampleData.ACCOUNTS, SampleData.CARD_XREF, SampleData.TRAN_CAT_BALANCES);
        dailyLines = RecordFile.readLines(SampleData.DAILY_TRANSACTIONS);
        first = DailyTransactionRecord.parse(dailyLines.get(0));
    }

    /** What a validator returns for a valid transaction: the cross-reference and the account as they are now. */
    private ValidationResult lookedUp(DailyTransactionRecord transaction) {
        CardXrefRecord xref = cardXrefs.findByCardNum(transaction.cardNum()).orElseThrow();
        return ValidationResult.valid(xref, accounts.findById(xref.acctId()).orElseThrow());
    }

    private void post(DailyTransactionRecord transaction) {
        poster.post(transaction, lookedUp(transaction));
    }

    private DailyTransactionRecord withAmount(DailyTransactionRecord t, String id, String amount) {
        return new DailyTransactionRecord(id, t.typeCd(), t.catCd(), t.source(), t.description(),
                new BigDecimal(amount), t.merchantId(), t.merchantName(), t.merchantCity(), t.merchantZip(),
                t.cardNum(), t.origTs(), t.procTs(), t.filler());
    }

    private DailyTransactionRecord withCategory(DailyTransactionRecord t, String id, String typeCd, String catCd) {
        return new DailyTransactionRecord(id, typeCd, catCd, t.source(), t.description(), t.amount(),
                t.merchantId(), t.merchantName(), t.merchantCity(), t.merchantZip(), t.cardNum(), t.origTs(),
                t.procTs(), t.filler());
    }

    @Test
    void thePosterBeanIsTheDatabasePoster() {
        assertThat(poster).isInstanceOf(DatabaseTransactionPoster.class);
    }

    // Check 1

    @Test
    @Tag("REQ-F-021")
    @Tag("REQ-F-022")
    @Tag("REQ-F-038")
    @Tag("REQ-F-043")
    void postedRowHasTheTwelveInputFieldsUnchangedAndTheClockTimestamp() {
        DailyTransactionRecord input = new DailyTransactionRecord(first.id(), first.typeCd(), first.catCd(),
                first.source(), first.description(), first.amount(), first.merchantId(), first.merchantName(),
                first.merchantCity(), first.merchantZip(), first.cardNum(), first.origTs(),
                "1999-12-31-23.59.59.990000", first.filler());

        post(input);

        TransactionRecord row = transactions.findById(input.id()).orElseThrow();
        assertThat(row.id()).isEqualTo(input.id());
        assertThat(row.typeCd()).isEqualTo(input.typeCd());
        assertThat(row.catCd()).isEqualTo(input.catCd());
        assertThat(row.source()).isEqualTo(input.source());
        assertThat(row.description()).isEqualTo(input.description());
        assertThat(row.amount()).isEqualTo(input.amount());
        assertThat(row.merchantId()).isEqualTo(input.merchantId());
        assertThat(row.merchantName()).isEqualTo(input.merchantName());
        assertThat(row.merchantCity()).isEqualTo(input.merchantCity());
        assertThat(row.merchantZip()).isEqualTo(input.merchantZip());
        assertThat(row.cardNum()).isEqualTo(input.cardNum());
        assertThat(row.origTs()).isEqualTo(input.origTs());
        // the first 304 characters of the 350 are those twelve fields
        assertThat(row.format().substring(0, 304)).isEqualTo(dailyLines.get(0).substring(0, 304));

        assertThat(row.procTs()).matches("\\d{4}-\\d\\d-\\d\\d-\\d\\d\\.\\d\\d\\.\\d\\d\\.\\d\\d0000");
        assertThat(row.procTs()).isEqualTo(NOW_TS);
        assertThat(row.format()).hasSize(350).endsWith(NOW_TS + " ".repeat(20));
        assertThat(transactions.count()).isEqualTo(1);
    }

    // Check 2

    @Test
    @Tag("REQ-F-023")
    @Tag("REQ-F-039")
    void positiveAmountGoesToBalanceAndCycleCredit() {
        AccountRecord before = lookedUp(first).account();

        post(withAmount(first, "T000000000000001", "50.00"));

        AccountRecord after = accounts.findById(before.id()).orElseThrow();
        assertThat(after.currBal()).isEqualTo(before.currBal().add(new BigDecimal("50.00")));
        assertThat(after.currCycCredit()).isEqualTo(before.currCycCredit().add(new BigDecimal("50.00")));
        assertThat(after.currCycDebit()).isEqualTo(before.currCycDebit());
        assertThat(after).isEqualTo(before.withBalances(after.currBal(), after.currCycCredit(), after.currCycDebit()));
    }

    @Test
    @Tag("REQ-F-023")
    @Tag("REQ-F-039")
    void negativeAmountGoesToBalanceAndCycleDebit() {
        AccountRecord before = lookedUp(first).account();

        post(withAmount(first, "T000000000000002", "-20.00"));

        AccountRecord after = accounts.findById(before.id()).orElseThrow();
        assertThat(after.currBal()).isEqualTo(before.currBal().subtract(new BigDecimal("20.00")));
        assertThat(after.currCycDebit()).isEqualTo(before.currCycDebit().subtract(new BigDecimal("20.00")));
        assertThat(after.currCycCredit()).isEqualTo(before.currCycCredit());
    }

    @Test
    @Tag("REQ-F-023")
    @Tag("REQ-F-039")
    void zeroAmountGoesToCycleCredit() {
        AccountRecord before = lookedUp(first).account();
        // a debit that is not zero, so a rewrite of the debit column would show
        accounts.update(before.withBalances(before.currBal(), new BigDecimal("7.00"), new BigDecimal("-3.00")));
        before = accounts.findById(before.id()).orElseThrow();

        post(withAmount(first, "T000000000000003", "0.00"));

        AccountRecord after = accounts.findById(before.id()).orElseThrow();
        assertThat(after).isEqualTo(before);
        assertThat(transactions.findById("T000000000000003")).isPresent();
    }

    @Test
    @Tag("REQ-F-023")
    @Tag("REQ-F-039")
    void theAccountWrittenIsTheOneTheValidatorReadPlusTheAmount() {
        DailyTransactionRecord a = withAmount(first, "T000000000000004", "50.00");
        DailyTransactionRecord b = withAmount(first, "T000000000000005", "-20.00");
        AccountRecord before = lookedUp(first).account();

        post(a);
        post(b);

        AccountRecord after = accounts.findById(before.id()).orElseThrow();
        assertThat(after.currBal()).isEqualTo(before.currBal().add(new BigDecimal("30.00")));
        assertThat(after.currCycCredit()).isEqualTo(before.currCycCredit().add(new BigDecimal("50.00")));
        assertThat(after.currCycDebit()).isEqualTo(before.currCycDebit().subtract(new BigDecimal("20.00")));
    }

    @Test
    @Tag("REQ-F-023")
    @Tag("REQ-F-039")
    void anAccountThatHasGoneByRewriteTimeDoesNotStopThePosting() {
        // CBTRN02C 2800: REWRITE INVALID KEY sets reason 109 and carries on (plan section 6, item 13)
        ValidationResult validation = lookedUp(first);
        accounts.deleteAll();

        poster.post(first, validation);

        assertThat(accounts.count()).isZero();
        assertThat(transactions.findById(first.id())).isPresent();
        assertThat(tranCatBalances.find(validation.xref().acctId(), first.typeCd(), first.catCd())).isPresent();
    }

    // Check 3

    @Test
    @Tag("REQ-F-024")
    @Tag("REQ-F-025")
    @Tag("REQ-F-040")
    @Tag("REQ-F-041")
    void missingCategoryBalanceIsCreatedWithTheAmount(CapturedOutput output) {
        String acctId = lookedUp(first).xref().acctId();
        DailyTransactionRecord t = withCategory(withAmount(first, "T000000000000006", "-12.34"), "T000000000000006",
                "09", "0009");
        assertThat(tranCatBalances.find(acctId, "09", "0009")).isEmpty();

        post(t);

        TranCatBalanceRecord created = tranCatBalances.find(acctId, "09", "0009").orElseThrow();
        assertThat(created.balance()).isEqualTo(new BigDecimal("-12.34"));
        assertThat(created.filler()).isEqualTo("0".repeat(22));
        assertThat(created.format()).isEqualTo(acctId + "09" + "0009" + "0000000123M" + "0".repeat(22));
        assertThat(tranCatBalances.count()).isEqualTo(51);
        assertThat(output.getOut())
                .contains("TCATBAL record not found for key : " + acctId + "090009.. Creating.");
    }

    @Test
    @Tag("REQ-F-024")
    @Tag("REQ-F-026")
    @Tag("REQ-F-040")
    @Tag("REQ-F-042")
    void existingCategoryBalanceHasTheAmountAdded(CapturedOutput output) {
        String acctId = lookedUp(first).xref().acctId();
        DailyTransactionRecord t = withCategory(first, "T000000000000007", "01", "0001");
        TranCatBalanceRecord before = tranCatBalances.find(acctId, "01", "0001").orElseThrow();

        post(t);
        post(withAmount(t, "T000000000000008", "-4.77"));

        TranCatBalanceRecord after = tranCatBalances.find(acctId, "01", "0001").orElseThrow();
        assertThat(after.balance()).isEqualTo(before.balance().add(first.amount()).subtract(new BigDecimal("4.77")));
        assertThat(after.filler()).isEqualTo(before.filler());
        assertThat(tranCatBalances.count()).isEqualTo(50);
        assertThat(output.getOut()).doesNotContain("TCATBAL record not found");
    }

    @Test
    @Tag("REQ-F-024")
    @Tag("REQ-F-040")
    void categoryBalanceKeyUsesTheAccountOfTheCrossReference() {
        ValidationResult validation = lookedUp(first);
        CardXrefRecord other = cardXrefs.findAll().stream()
                .filter(x -> !x.acctId().equals(validation.xref().acctId())).findFirst().orElseThrow();
        DailyTransactionRecord t = withCategory(first, "T000000000000009", "09", "0009");

        poster.post(t, ValidationResult.valid(other, accounts.findById(other.acctId()).orElseThrow()));

        assertThat(tranCatBalances.find(other.acctId(), "09", "0009")).isPresent();
        assertThat(tranCatBalances.find(validation.xref().acctId(), "09", "0009")).isEmpty();
    }

    // Check 5

    @Test
    @Tag("REQ-F-022")
    void aSecondTransactionWithAnIdAlreadyPostedFails() {
        post(first);

        assertThatThrownBy(() -> post(first)).isInstanceOf(DuplicateKeyException.class);
        assertThat(transactions.count()).isEqualTo(1);
    }

    @Test
    @Tag("REQ-F-022")
    void aDuplicateInsideTheCallersDatabaseTransactionLeavesNoBalanceChange() {
        post(first);
        ValidationResult validation = lookedUp(first);
        AccountRecord accountBefore = validation.account();
        List<TranCatBalanceRecord> balancesBefore = tranCatBalances.findAll();

        assertThatThrownBy(() -> inTransaction.executeWithoutResult(status -> poster.post(first, validation)))
                .isInstanceOf(DuplicateKeyException.class);

        assertThat(accounts.findById(accountBefore.id())).contains(accountBefore);
        assertThat(tranCatBalances.findAll()).isEqualTo(balancesBefore);
        assertThat(transactions.count()).isEqualTo(1);
    }

    // Check 6

    @Test
    @Tag("REQ-F-025")
    @Tag("REQ-F-026")
    @Tag("REQ-F-041")
    @Tag("REQ-F-042")
    void postingThe262TransactionsNotInTheCobolRejectFileLeaves100CategoryBalanceRows(CapturedOutput output) {
        Set<String> rejected = new HashSet<>();
        for (String reject : RecordFile.readLines(S1_REJECTS)) {
            assertThat(reject).hasSize(430);
            rejected.add(reject.substring(0, 350));
        }
        assertThat(rejected).hasSize(38);
        assertThat(dailyLines).containsAll(rejected);

        int posted = 0;
        for (String line : dailyLines) {
            if (!rejected.contains(line)) {
                DailyTransactionRecord transaction = DailyTransactionRecord.parse(line);
                inTransaction.executeWithoutResult(status -> post(transaction));
                posted++;
            }
        }

        assertThat(posted).isEqualTo(262);
        assertThat(transactions.count()).isEqualTo(262);
        assertThat(tranCatBalances.count()).isEqualTo(100);
        assertThat(tranCatBalances.findAll().stream().filter(b -> b.filler().equals("0".repeat(22))).count())
                .isEqualTo(100);
        assertThat(output.getOut().lines().filter(l -> l.matches(
                "TCATBAL record not found for key : \\d{11}.{2}\\d{4}\\.\\. Creating\\.")).count()).isEqualTo(50);
        assertThat(transactions.findAll()).allMatch(t -> t.procTs().equals(NOW_TS));
    }
}
