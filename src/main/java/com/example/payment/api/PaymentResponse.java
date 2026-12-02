package com.example.payment.api;

import com.example.payment.model.Payment;
import com.example.payment.model.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID id,
        BigDecimal amount,
        String currency,
        String description,
        PaymentStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(payment.getId(), payment.getAmount(), payment.getCurrency(),
                payment.getDescription(), payment.getStatus(), payment.getCreatedAt(), payment.getUpdatedAt());
    }
}
