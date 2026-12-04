package com.frauddetection.simulation.service;

import com.frauddetection.common.config.LocationsProperties;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.ProcessTransactionCommand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SyntheticTransactionGeneratorTest {

    private LocationsProperties locationsProperties;

    @BeforeEach
    void setUp() {
        locationsProperties = new LocationsProperties();
        locationsProperties.setAllowed(List.of(
                "Chennai", "Mumbai", "Delhi", "Bengaluru", "Hyderabad", "Kolkata", "Pune",
                "Ahmedabad", "Jaipur", "Kochi", "Coimbatore", "Lucknow", "Dubai", "Singapore", "London", "New York"));
    }

    @Test
    void isReproducibleWithFixedSeed() {
        UUID customerId = UUID.randomUUID();
        var g1 = new SyntheticTransactionGenerator(locationsProperties, new Random(42L));
        var g2 = new SyntheticTransactionGenerator(locationsProperties, new Random(42L));

        for (int i = 0; i < 20; i++) {
            assertThat(g1.generate(customerId, "Chennai", List.of("Chennai")))
                    .isEqualTo(g2.generate(customerId, "Chennai", List.of("Chennai")));
        }
    }

    @Test
    void distributionsAndBoundsHoldOverTenThousandSamples() {
        UUID customerId = UUID.randomUUID();
        var generator = new SyntheticTransactionGenerator(locationsProperties, new Random(12345L));
        int upiCount = 0;
        int familiarCount = 0;

        for (int i = 0; i < 10_000; i++) {
            ProcessTransactionCommand cmd = generator.generate(customerId, "Chennai", List.of("Chennai"));
            assertThat(cmd.amount()).isBetween(new BigDecimal("50.00"), new BigDecimal("5000.00"));
            assertThat(cmd.amount().scale()).isEqualTo(2);
            assertThat(SyntheticTransactionGenerator.MERCHANTS).contains(cmd.merchantName());
            assertThat(locationsProperties.getAllowed()).contains(cmd.location());
            assertThat(cmd.source()).isEqualTo(TransactionSource.AUTO_SIMULATION);

            if (cmd.transactionType() == TransactionType.UPI) {
                upiCount++;
            }
            if ("Chennai".equals(cmd.location())) {
                familiarCount++;
            }
        }

        double upiRatio = upiCount / 10_000.0;
        double familiarRatio = familiarCount / 10_000.0;
        assertThat(upiRatio).isBetween(0.57, 0.63);
        assertThat(familiarRatio).isBetween(0.88, 0.93);
    }
}
