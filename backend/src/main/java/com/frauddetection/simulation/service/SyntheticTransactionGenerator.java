package com.frauddetection.simulation.service;

import com.frauddetection.common.config.LocationsProperties;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.ProcessTransactionCommand;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Generates realistic synthetic transactions per DESIGN §7.3 (no real customer/payment data).
 */
@Component
public class SyntheticTransactionGenerator {

    public static final List<String> MERCHANTS = List.of(
            "Grocery Mart",
            "Metro Fuel Station",
            "Quick Bites Cafe",
            "City Cab Services",
            "Online Bazaar",
            "Pharmacy Plus",
            "Electro World",
            "Book Haven",
            "Fashion Street",
            "Movie Palace",
            "Mobile Recharge Hub",
            "Utility Bill Pay",
            "Fresh Veg Market",
            "Gadget Galaxy",
            "Travel Express",
            "Home Decor Hub",
            "Fitness First Gym",
            "Pet Supplies Co",
            "Coffee Corner",
            "Digital Subscriptions Ltd",
            "Jewel Palace",
            "Stationery Depot"
    );

    private static final double MIN_AMOUNT = 50.0;
    private static final double MAX_AMOUNT = 5000.0;
    private static final double LOG_MIN = Math.log(MIN_AMOUNT);
    private static final double LOG_MAX = Math.log(MAX_AMOUNT);
    private static final double UPI_PROBABILITY = 0.60;
    private static final double FAMILIAR_LOCATION_PROBABILITY = 0.90;

    private final LocationsProperties locationsProperties;
    private final Random random;

    @Autowired
    public SyntheticTransactionGenerator(LocationsProperties locationsProperties) {
        this(locationsProperties, new Random());
    }

    public SyntheticTransactionGenerator(LocationsProperties locationsProperties, Random random) {
        this.locationsProperties = locationsProperties;
        this.random = random;
    }

    /**
     * Generates one synthetic {@link ProcessTransactionCommand} for the given customer.
     */
    public ProcessTransactionCommand generate(
            UUID customerId,
            String registeredLocation,
            List<String> familiarLocations) {
        String merchant = MERCHANTS.get(random.nextInt(MERCHANTS.size()));
        BigDecimal amount = sampleLogUniformAmount();
        TransactionType type = random.nextDouble() < UPI_PROBABILITY ? TransactionType.UPI : TransactionType.CARD;
        String location = pickLocation(registeredLocation, familiarLocations);

        return new ProcessTransactionCommand(
                customerId,
                amount,
                merchant,
                type,
                location,
                TransactionSource.AUTO_SIMULATION);
    }

    private BigDecimal sampleLogUniformAmount() {
        double value = Math.exp(LOG_MIN + random.nextDouble() * (LOG_MAX - LOG_MIN));
        BigDecimal amount = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
        if (amount.compareTo(BigDecimal.valueOf(50.00)) < 0) {
            return new BigDecimal("50.00");
        }
        if (amount.compareTo(BigDecimal.valueOf(5000.00)) > 0) {
            return new BigDecimal("5000.00");
        }
        return amount;
    }

    private String pickLocation(String registeredLocation, List<String> familiarLocations) {
        List<String> allowed = locationsProperties.getAllowed();
        if (random.nextDouble() < FAMILIAR_LOCATION_PROBABILITY) {
            if (familiarLocations != null && !familiarLocations.isEmpty()) {
                return familiarLocations.get(random.nextInt(familiarLocations.size()));
            }
            if (registeredLocation != null && !registeredLocation.isBlank()) {
                return registeredLocation;
            }
        }
        return allowed.get(random.nextInt(allowed.size()));
    }
}
