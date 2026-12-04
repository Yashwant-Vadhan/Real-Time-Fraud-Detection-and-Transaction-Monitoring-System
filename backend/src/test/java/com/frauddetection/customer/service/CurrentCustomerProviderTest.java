package com.frauddetection.customer.service;

import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.domain.CustomerProfile;
import com.frauddetection.customer.repository.CustomerProfileRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CurrentCustomerProviderTest {

    @Mock
    private CustomerProfileRepository customerProfileRepository;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void resolvesCustomerIdFromAuthenticatedJwtSubject() {
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("tok")
                .header("alg", "HS256")
                .subject(userId.toString())
                .claim("role", "CUSTOMER")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));

        CustomerProfile profile = new CustomerProfile(customerId, userId, "Chennai", Instant.now());
        when(customerProfileRepository.findByUserId(userId)).thenReturn(Optional.of(profile));

        CurrentCustomerProvider provider = new CurrentCustomerProvider(customerProfileRepository);
        assertThat(provider.getCurrentCustomerId()).isEqualTo(customerId);
    }

    @Test
    void throwsUnauthenticatedWhenSecurityContextEmpty() {
        CurrentCustomerProvider provider = new CurrentCustomerProvider(customerProfileRepository);
        assertThatThrownBy(provider::getCurrentCustomerId)
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.UNAUTHENTICATED);
    }

    @Test
    void throwsNotFoundWhenProfileMissingForUser() {
        UUID userId = UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("tok")
                .header("alg", "HS256")
                .subject(userId.toString())
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        when(customerProfileRepository.findByUserId(userId)).thenReturn(Optional.empty());

        CurrentCustomerProvider provider = new CurrentCustomerProvider(customerProfileRepository);
        assertThatThrownBy(provider::getCurrentCustomerId)
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }
}
