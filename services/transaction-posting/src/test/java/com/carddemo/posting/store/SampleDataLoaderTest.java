package com.carddemo.posting.store;

import com.carddemo.posting.SampleData;
import com.carddemo.posting.record.AccountRecord;
import com.carddemo.posting.record.CardXrefRecord;
import com.carddemo.posting.record.DailyTransactionRecord;
import com.carddemo.posting.record.RecordFile;
import com.carddemo.posting.record.TranCatBalanceRecord;
import com.carddemo.posting.record.TransactionRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class SampleDataLoaderTest {

    @Autowired SampleDataLoader loader;
    @Autowired AccountRepository accounts;
    @Autowired CardXrefRepository cardXrefs;
    @Autowired TranCatBalanceRepository tranCatBalances;
    @Autowired TransactionRepository transactions;
    @Autowired PostingRunRepository runs;
    @Autowired DailyRejectRepository rejects;

    @BeforeEach
    void load() {
        transactions.deleteAll();
        loader.load(SampleData.ACCOUNTS, SampleData.CARD_XREF, SampleData.TRAN_CAT_BALANCES);
    }

    @Test
    void fillsEachTableWithFiftyRows() {
        assertThat(accounts.count()).isEqualTo(50);
        assertThat(cardXrefs.count()).isEqualTo(50);
        assertThat(tranCatBalances.count()).isEqualTo(50);
    }

    @Test
    void loadingTwiceStillGivesFiftyRows() {
        SampleDataLoader.Counts counts =
                loader.load(SampleData.ACCOUNTS, SampleData.CARD_XREF, SampleData.TRAN_CAT_BALANCES);
        assertThat(counts).isEqualTo(new SampleDataLoader.Counts(50, 50, 50));
        assertThat(accounts.count()).isEqualTo(50);
        assertThat(cardXrefs.count()).isEqualTo(50);
        assertThat(tranCatBalances.count()).isEqualTo(50);
    }

    @Test
    void accountOneHasBalance194AndCreditLimit2020() {
        AccountRecord account = accounts.findById("00000000001").orElseThrow();
        assertThat(account.currBal()).isEqualTo(new BigDecimal("194.00"));
        assertThat(account.creditLimit()).isEqualTo(new BigDecimal("2020.00"));
        assertThat(account.expirationDate()).isEqualTo("2025-05-20");
        assertThat(accounts.findById("99999999999")).isEmpty();
    }

    @Test
    void tablesReadBackInKeyOrderAsTheLoadedRecords() {
        assertThat(accounts.findAll().stream().map(AccountRecord::format))
                .containsExactlyElementsOf(sorted(RecordFile.readPadded(SampleData.ACCOUNTS, 300)));
        assertThat(cardXrefs.findAll().stream().map(CardXrefRecord::format))
                .containsExactlyElementsOf(sorted(RecordFile.readPadded(SampleData.CARD_XREF, 50)));
        assertThat(tranCatBalances.findAll().stream().map(TranCatBalanceRecord::format))
                .containsExactlyElementsOf(sorted(RecordFile.readPadded(SampleData.TRAN_CAT_BALANCES, 50)));
    }

    private static List<String> sorted(List<String> records) {
        return records.stream().sorted().toList();
    }

    @Test
    void lookupsByKey() {
        DailyTransactionRecord first = DailyTransactionRecord.parse(
                RecordFile.readLines(SampleData.DAILY_TRANSACTIONS).get(0));
        CardXrefRecord xref = cardXrefs.findByCardNum(first.cardNum()).orElseThrow();
        assertThat(accounts.findById(xref.acctId())).isPresent();
        assertThat(cardXrefs.findByCardNum("0000000000000000")).isEmpty();

        TranCatBalanceRecord balance = tranCatBalances.find("00000000001", "01", "0001").orElseThrow();
        assertThat(balance.balance()).isEqualTo(new BigDecimal("0.00"));
        assertThat(tranCatBalances.find("00000000001", "09", "0001")).isEmpty();
    }

    @Test
    void accountAndCategoryBalanceUpdates() {
        AccountRecord account = accounts.findById("00000000001").orElseThrow();
        AccountRecord changed = account.withBalances(
                new BigDecimal("244.00"), new BigDecimal("50.00"), new BigDecimal("-20.00"));
        assertThat(accounts.update(changed)).isTrue();
        assertThat(accounts.findById("00000000001")).contains(changed);
        assertThat(accounts.update(new AccountRecord("99999999999", "Y", BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, "", "", "", BigDecimal.ZERO, BigDecimal.ZERO, "", "", ""))).isFalse();

        TranCatBalanceRecord created = new TranCatBalanceRecord("00000000001", "09", "0009", new BigDecimal("12.34"), "");
        tranCatBalances.insert(created);
        assertThat(tranCatBalances.update(created.withBalance(new BigDecimal("-1.00")))).isTrue();
        assertThat(tranCatBalances.find("00000000001", "09", "0009").orElseThrow().balance())
                .isEqualTo(new BigDecimal("-1.00"));
        assertThat(tranCatBalances.count()).isEqualTo(51);
    }

    @Test
    void transactionInsertReadAndDuplicateKey() {
        List<String> lines = RecordFile.readLines(SampleData.DAILY_TRANSACTIONS);
        for (String line : lines) {
            transactions.insert(DailyTransactionRecord.parse(line).toTransaction("2026-01-02-03.04.05.060000"));
        }
        assertThat(transactions.count()).isEqualTo(300);
        TransactionRecord first = transactions.findById("0000000000683580").orElseThrow();
        assertThat(first.amount()).isEqualTo(new BigDecimal("504.77"));
        assertThat(first.format().substring(0, 304)).isEqualTo(lines.get(0).substring(0, 304));
        assertThat(transactions.findAll()).extracting(TransactionRecord::id).isSorted();
        assertThatThrownBy(() -> transactions.insert(first)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void postingRunAndRejects() {
        long runId = runs.start("dailytran.txt");
        PostingRun started = runs.findById(runId).orElseThrow();
        assertThat(started.inputName()).isEqualTo("dailytran.txt");
        assertThat(started.finishedAt()).isNull();
        assertThat(started.returnCode()).isNull();

        String record = RecordFile.readLines(SampleData.DAILY_TRANSACTIONS).get(0);
        rejects.insert(new DailyReject(runId, 2, record, 103, "TRANSACTION RECEIVED AFTER ACCT EXPIRATION"));
        rejects.insert(new DailyReject(runId, 1, record, 102, "OVERLIMIT TRANSACTION"));
        assertThat(rejects.findByRunId(runId)).containsExactly(
                new DailyReject(runId, 1, record, 102, "OVERLIMIT TRANSACTION"),
                new DailyReject(runId, 2, record, 103, "TRANSACTION RECEIVED AFTER ACCT EXPIRATION"));

        runs.finish(runId, 300, 2, 4);
        PostingRun finished = runs.findById(runId).orElseThrow();
        assertThat(finished.processed()).isEqualTo(300);
        assertThat(finished.rejected()).isEqualTo(2);
        assertThat(finished.returnCode()).isEqualTo(4);
        assertThat(finished.finishedAt()).isNotNull();
        assertThat(runs.start("again")).isGreaterThan(runId);
        assertThat(runs.findById(-1)).isEmpty();
    }
}
