package com.frauddetection.auth.dto;

import com.frauddetection.common.config.LocationsProperties;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.stereotype.Component;

@Component
public class AllowedLocationValidator implements ConstraintValidator<AllowedLocation, String> {

    private final LocationsProperties locationsProperties;

    public AllowedLocationValidator(LocationsProperties locationsProperties) {
        this.locationsProperties = locationsProperties;
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return false;
        }
        return locationsProperties.findCanonical(value) != null;
    }
}
