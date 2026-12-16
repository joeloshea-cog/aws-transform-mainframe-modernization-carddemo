package com.carddemo.posting;

import com.carddemo.posting.output.RejectSink;
import com.carddemo.posting.output.FileAndTableRejectSink;
import com.carddemo.posting.posting.Clock;
import com.carddemo.posting.posting.DatabaseTransactionPoster;
import com.carddemo.posting.posting.SystemClock;
import com.carddemo.posting.posting.TransactionPoster;
import com.carddemo.posting.record.DailyTransactionRecord;
import com.carddemo.posting.validation.CobolTransactionValidator;
import com.carddemo.posting.validation.TransactionValidator;
import com.carddemo.posting.validation.ValidationResult;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class StubWiringTest {

    @Nested
    @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    class WithNoOtherBeans {

        @Autowired TransactionValidator validator;
        @Autowired TransactionPoster poster;
        @Autowired RejectSink rejectSink;
        @Autowired Clock clock;

        @Test
        void theServiceStartsWithTheRealBeansAndTheSystemClock() {
            assertThat(validator).isInstanceOf(CobolTransactionValidator.class);
            assertThat(poster).isInstanceOf(DatabaseTransactionPoster.class);
            assertThat(rejectSink).isInstanceOf(FileAndTableRejectSink.class);
            assertThat(clock).isInstanceOf(SystemClock.class);
            assertThat(clock.now()).isNotNull();
        }
    }

    @Nested
    @SpringBootTest
    @Import(WithOwnBeans.Replacements.class)
    class WithOwnBeans {

        @TestConfiguration
        static class Replacements {
            @Bean
            TransactionValidator rejectingValidator() {
                return (DailyTransactionRecord t) -> ValidationResult.rejected(102, "OVERLIMIT TRANSACTION", null, null);
            }

            @Bean
            Clock fixedClock() {
                return () -> LocalDateTime.of(2026, 1, 2, 3, 4, 5);
            }
        }

        @Autowired TransactionValidator validator;
        @Autowired TransactionPoster poster;
        @Autowired Clock clock;

        @Test
        void aBeanOfTheInterfaceReplacesItsStubOnly() {
            assertThat(validator.validate(null).reasonCode()).isEqualTo(102);
            assertThat(clock.now()).isEqualTo(LocalDateTime.of(2026, 1, 2, 3, 4, 5));
            assertThat(poster).isInstanceOf(DatabaseTransactionPoster.class);
        }
    }
}
