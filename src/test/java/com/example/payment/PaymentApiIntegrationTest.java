package com.example.payment;

import com.example.payment.model.PaymentStatus;
import com.example.payment.repository.PaymentAuditLogRepository;
import com.example.payment.repository.PaymentRepository;
import com.example.payment.repository.PaymentTransactionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private PaymentTransactionRepository transactionRepository;

    @Autowired
    private PaymentAuditLogRepository auditLogRepository;

    @BeforeEach
    void clearDatabase() {
        auditLogRepository.deleteAll();
        transactionRepository.deleteAll();
        paymentRepository.deleteAll();
    }

    @Test
    void createsPaymentAndReturnsOriginalForRepeatedIdempotencyKey() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "amount", new BigDecimal("25.50"),
                "currency", "USD",
                "description", "Order payment"));

        mockMvc.perform(post("/api/payments")
                        .with(httpBasic("test-user", "test-password"))
                        .header("Idempotency-Key", "order-123")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.amount").value(25.50))
                .andExpect(jsonPath("$.status").value(PaymentStatus.PENDING.name()));

        mockMvc.perform(post("/api/payments")
                        .with(httpBasic("test-user", "test-password"))
                        .header("Idempotency-Key", "order-123")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(paymentRepository.findAll().getFirst().getId().toString()));

        org.junit.jupiter.api.Assertions.assertEquals(1, paymentRepository.count());
        org.junit.jupiter.api.Assertions.assertEquals(1, transactionRepository.count());
        org.junit.jupiter.api.Assertions.assertEquals(1, auditLogRepository.count());
    }

    @Test
    void refundIsIdempotentAndIsRecordedInTransactionAndAuditHistory() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("amount", 10, "currency", "USD"));
        String paymentResponse = mockMvc.perform(post("/api/payments")
                        .with(httpBasic("test-user", "test-password"))
                        .header("Idempotency-Key", "order-to-refund")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID paymentId = UUID.fromString(objectMapper.readTree(paymentResponse).get("id").asText());

        mockMvc.perform(patch("/api/payments/{id}/status", paymentId)
                        .with(httpBasic("test-user", "test-password"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"SUCCEEDED"}
                                """))
                .andExpect(status().isOk());

        for (int attempt = 0; attempt < 2; attempt++) {
            mockMvc.perform(post("/api/payments/{id}/refund", paymentId)
                            .with(httpBasic("test-user", "test-password"))
                            .header("Idempotency-Key", "refund-123"))
                    .andExpect(status().is(attempt == 0 ? 201 : 200))
                    .andExpect(jsonPath("$.status").value(PaymentStatus.REFUNDED.name()));
        }

        mockMvc.perform(get("/api/payments/{id}/transactions", paymentId)
                        .with(httpBasic("test-user", "test-password")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].type").value("REFUND"));

        mockMvc.perform(get("/api/payments/{id}/audit", paymentId)
                        .with(httpBasic("test-user", "test-password")))
                .andExpect(status().isOk())
                        .andExpect(jsonPath("$", hasSize(3)))
                        .andExpect(jsonPath("$[2].newStatus").value("REFUNDED"));
    }

    @Test
    void rejectsReuseOfPaymentIdempotencyKeyWithDifferentRequest() throws Exception {
        String firstBody = objectMapper.writeValueAsString(Map.of("amount", 10, "currency", "USD"));
        String differentBody = objectMapper.writeValueAsString(Map.of("amount", 11, "currency", "USD"));
        var credentials = httpBasic("test-user", "test-password");

        mockMvc.perform(post("/api/payments")
                                .with(credentials)
                                .header("Idempotency-Key", "same-key")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(firstBody))
                        .andExpect(status().isCreated());

        mockMvc.perform(post("/api/payments")
                                .with(credentials)
                                .header("Idempotency-Key", "same-key")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(differentBody))
                        .andExpect(status().isConflict());
    }

    @Test
    void rejectsInvalidPaymentAndUnauthenticatedRequest() throws Exception {
        mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "invalid-order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":0,"currency":"usd"}
                                """))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/payments")
                        .with(httpBasic("test-user", "test-password"))
                        .header("Idempotency-Key", "invalid-order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":0,"currency":"usd"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsStatusChangeAfterPaymentHasSucceeded() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("amount", 10, "currency", "USD"));
        String response = mockMvc.perform(post("/api/payments")
                        .with(httpBasic("test-user", "test-password"))
                        .header("Idempotency-Key", "terminal-payment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn().getResponse().getContentAsString();
        UUID paymentId = UUID.fromString(objectMapper.readTree(response).get("id").asText());

        mockMvc.perform(patch("/api/payments/{id}/status", paymentId)
                        .with(httpBasic("test-user", "test-password"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"SUCCEEDED"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/payments/{id}/status", paymentId)
                        .with(httpBasic("test-user", "test-password"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"FAILED"}
                                """))
                .andExpect(status().isConflict());
    }
}
