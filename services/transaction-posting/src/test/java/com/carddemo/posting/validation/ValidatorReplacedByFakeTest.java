package com.carddemo.posting.validation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

/** Other stories test against a fake validator bean; it must still win over the real one. */
@SpringBootTest
@Import(ValidatorReplacedByFakeTest.Fake.class)
class ValidatorReplacedByFakeTest {

    @TestConfiguration
    static class Fake {
        @Bean
        TransactionValidator acceptEverything() {
            return transaction -> ValidationResult.valid(null, null);
        }
    }

    @Autowired TransactionValidator validator;

    @Test
    void aFakeValidatorBeanTakesThePlaceOfTheCobolValidator() {
        assertThat(validator).isNotInstanceOf(CobolTransactionValidator.class);
        assertThat(validator.validate(null).isValid()).isTrue();
    }
}
