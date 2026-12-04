package com.frauddetection.support;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TestDataBuildersTest {

    @Test
    void buildsSyntheticUserAndTransactionSpecsWithCanonicalDefaultsAndNormalization() {
        MutableClock clock = new MutableClock();
        TestDataBuilders builders = new TestDataBuilders(null, clock, 4);

        TestDataBuilders.UserSpec customer = builders.user()
                .name("Asha R")
                .email("Asha@Example.Test")
                .registeredLocation("Bengaluru")
                .build();
        assertThat(customer.role()).isEqualTo("CUSTOMER");
        assertThat(customer.enabled()).isTrue();
        assertThat(customer.createdAt()).isEqualTo(clock.instant());

        TestDataBuilders.UserSpec admin = builders.user().admin().build();
        assertThat(admin.role()).isEqualTo("ADMIN");

        UUID customerId = UUID.randomUUID();
        TestDataBuilders.TransactionSpec txn = builders.transaction(customerId)
                .amount("1234.567")
                .merchantName("  Coffee   Corner  ")
                .transactionType("CARD")
                .location("  New   York ")
                .build();
        assertThat(txn.customerId()).isEqualTo(customerId);
        assertThat(txn.amount()).isEqualByComparingTo(new BigDecimal("1234.57"));
        assertThat(txn.amount().scale()).isEqualTo(2);
        assertThat(txn.transactionTimestamp()).isEqualTo(clock.instant());
        assertThat(TestDataBuilders.normalize(txn.merchantName())).isEqualTo("coffee corner");
        assertThat(TestDataBuilders.normalize(txn.location())).isEqualTo("new york");
    }
}
