package com.carddemo.posting;

import com.carddemo.posting.output.RejectSink;
import com.carddemo.posting.output.StubRejectSink;
import com.carddemo.posting.posting.Clock;
import com.carddemo.posting.posting.StubTransactionPoster;
import com.carddemo.posting.posting.SystemClock;
import com.carddemo.posting.posting.TransactionPoster;
import com.carddemo.posting.validation.StubTransactionValidator;
import com.carddemo.posting.validation.TransactionValidator;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Supplies a stub for each interface that has no other bean. A story replaces a stub by adding
 * its own implementation as a Spring bean; nothing here needs to change.
 */
@AutoConfiguration
public class StubAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    TransactionValidator stubTransactionValidator() {
        return new StubTransactionValidator();
    }

    @Bean
    @ConditionalOnMissingBean
    TransactionPoster stubTransactionPoster() {
        return new StubTransactionPoster();
    }

    @Bean
    @ConditionalOnMissingBean
    RejectSink stubRejectSink() {
        return new StubRejectSink();
    }

    @Bean
    @ConditionalOnMissingBean
    Clock systemClock() {
        return new SystemClock();
    }
}
