package com.carddemo.posting.run;

import com.carddemo.posting.output.RejectSink;
import com.carddemo.posting.posting.TransactionPoster;
import com.carddemo.posting.record.DailyTransactionRecord;
import com.carddemo.posting.store.TransactionRepository;
import com.carddemo.posting.validation.TransactionValidator;
import com.carddemo.posting.validation.ValidationResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Fakes of the other stories' parts, used only when {@code posting.test.fakes=true}. Primary, so
 * they still win once the real validator, poster and reject sink exist.
 */
@Configuration
@ConditionalOnProperty("posting.test.fakes")
public class Fakes {

    /** Rejects every {@code rejectEvery}-th record with code 102; 0 accepts everything. */
    public static class FakeValidator implements TransactionValidator {
        public int rejectEvery;
        private int seen;

        @Override
        public ValidationResult validate(DailyTransactionRecord transaction) {
            seen++;
            return rejectEvery > 0 && seen % rejectEvery == 0
                    ? ValidationResult.rejected(102, "OVERLIMIT TRANSACTION", null, null)
                    : ValidationResult.valid(null, null);
        }

        void reset() {
            seen = 0;
            rejectEvery = 0;
        }
    }

    /** Writes the transaction row, as the real poster will, then fails if told to. */
    public static class FakePoster implements TransactionPoster {
        public final List<String> postedIds = new ArrayList<>();
        /** 1-based call that throws after its row is written; 0 never. */
        public int failOnCall;
        private final TransactionRepository transactions;

        FakePoster(TransactionRepository transactions) {
            this.transactions = transactions;
        }

        @Override
        public void post(DailyTransactionRecord transaction, ValidationResult validation) {
            transactions.insert(transaction.toTransaction("2026-01-02-03.04.05.060000"));
            postedIds.add(transaction.format().substring(0, 16));
            if (postedIds.size() == failOnCall) {
                throw new IllegalStateException("fake posting failure");
            }
        }

        void reset() {
            postedIds.clear();
            failOnCall = 0;
            transactions.deleteAll();
        }
    }

    public static class FakeRejectSink implements RejectSink {
        public final List<String> rejects = new ArrayList<>();
        public int opened;
        public int closed;

        @Override
        public void open(long runId, Path rejectFile) {
            opened++;
        }

        @Override
        public void reject(String dailyRecord, int reasonCode, String description) {
            rejects.add(dailyRecord);
        }

        @Override
        public void close() {
            closed++;
        }

        void reset() {
            rejects.clear();
            opened = 0;
            closed = 0;
        }
    }

    @Bean
    @Primary
    FakeValidator fakeValidator(@Value("${posting.test.reject-every:0}") int rejectEvery) {
        FakeValidator validator = new FakeValidator();
        validator.rejectEvery = rejectEvery;
        return validator;
    }

    @Bean
    @Primary
    FakePoster fakePoster(TransactionRepository transactions) {
        transactions.deleteAll();
        return new FakePoster(transactions);
    }

    @Bean
    @Primary
    FakeRejectSink fakeRejectSink() {
        return new FakeRejectSink();
    }
}
