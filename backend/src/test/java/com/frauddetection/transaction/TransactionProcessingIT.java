package com.frauddetection.transaction;

import com.frauddetection.auth.dto.RegisterRequest;
import com.frauddetection.auth.dto.RegisterResponse;
import com.frauddetection.auth.service.RegistrationService;
import com.frauddetection.common.exception.GlobalExceptionHandler;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.risk.repository.RiskAssessmentRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.ProcessTransactionCommand;
import com.frauddetection.transaction.dto.TransactionDetailResponse;
import com.frauddetection.transaction.repository.TransactionRepository;
import com.frauddetection.transaction.service.TransactionProcessingService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;

class TransactionProcessingIT extends AbstractIntegrationTest {

    @Autowired
    private TransactionProcessingService transactionProcessingService;

    @Autowired
    private TransactionRepository transactionRepository;

    @MockitoSpyBean
    private RiskAssessmentRepository riskAssessmentRepository;

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private CustomerQueryService customerQueryService;

    @Autowired
    private DataSource dataSource;

    @Test
    void persistsTransactionAndRiskAssessmentAtomically() {
        RegisterResponse user = registrationService.register(
                new RegisterRequest("Kavya P", "kavya.pipe@example.com", "Secret123", "Hyderabad"));
        UUID customerId = customerQueryService.findCustomerIdByUserId(user.id()).orElseThrow();

        TransactionDetailResponse res = transactionProcessingService.process(new ProcessTransactionCommand(
                customerId,
                new BigDecimal("1999.00"),
                "Metro Mart",
                TransactionType.CARD,
                "Hyderabad",
                TransactionSource.MANUAL));

        assertThat(transactionRepository.findById(res.id())).isPresent();
        var assessmentOpt = riskAssessmentRepository.findByTransactionId(res.id());
        assertThat(assessmentOpt).isPresent();
        var assessment = assessmentOpt.orElseThrow();
        assertThat(assessment.getRiskScore()).isEqualTo((short) 0);
        assertThat(assessment.getRawScore()).isZero();
        assertThat(assessment.getExplanation()).contains("No rules triggered.");
        assertThat(assessment.getConfigSnapshot().rules()).isNotNull();
        assertThat(assessment.getConfigSnapshot().thresholds().suspiciousMin()).isEqualTo(30);
        assertThat(assessment.getConfigSnapshot().thresholds().highRiskMin()).isEqualTo(60);
    }

    @Test
    void rollsBackTransactionWhenFailureOccursAfterPersistence() {
        RegisterResponse user = registrationService.register(
                new RegisterRequest("Arjun R", "arjun.rollback@example.com", "Secret123", "Chennai"));
        UUID customerId = customerQueryService.findCustomerIdByUserId(user.id()).orElseThrow();

        Mockito.doThrow(new IllegalStateException("simulated failure after tx save"))
                .when(riskAssessmentRepository)
                .save(any());

        assertThatThrownBy(() -> transactionProcessingService.process(new ProcessTransactionCommand(
                customerId,
                new BigDecimal("500.00"),
                "Book Store",
                TransactionType.UPI,
                "Chennai",
                TransactionSource.MANUAL)))
                .isInstanceOf(IllegalStateException.class);

        assertThat(transactionRepository.count()).isZero();
    }

    @Test
    void heldLockPast10SecondsFailsAndMapsTo503ProcessingBusy() throws Exception {
        RegisterResponse user = registrationService.register(
                new RegisterRequest("Vikram S", "vikram.lock@example.com", "Secret123", "Pune"));
        UUID customerId = customerQueryService.findCustomerIdByUserId(user.id()).orElseThrow();

        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id FROM customer_profiles WHERE id = ? FOR UPDATE")) {
                ps.setObject(1, customerId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertThat(rs.next()).isTrue();
                }

                Throwable thrown = null;
                try {
                    transactionProcessingService.process(new ProcessTransactionCommand(
                            customerId,
                            new BigDecimal("100.00"),
                            "Cafe",
                            TransactionType.UPI,
                            "Pune",
                            TransactionSource.MANUAL));
                } catch (Throwable t) {
                    thrown = t;
                } finally {
                    conn.rollback();
                }

                assertThat(thrown).isInstanceOf(Exception.class);
                var responseEntity = new GlobalExceptionHandler()
                        .handleLockTimeout((Exception) thrown, new MockHttpServletRequest("POST", "/api/v1/customer/transactions"));
                assertThat(responseEntity.getStatusCode().value()).isEqualTo(503);
                assertThat(responseEntity.getBody()).isNotNull();
                assertThat(responseEntity.getBody().code()).isEqualTo("PROCESSING_BUSY");
            }
        }
    }
}
