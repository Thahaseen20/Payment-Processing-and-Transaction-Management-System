package com.example.payment.api;

import com.example.payment.model.PaymentStatus;
import com.example.payment.model.PaymentTransaction;
import com.example.payment.model.TransactionType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransactionResponse(
        UUID id,
        UUID paymentId,
        UUID reference,
        TransactionType type,
        PaymentStatus status,
        BigDecimal amount,
        String currency,
        Instant createdAt
) {
    public static TransactionResponse from(PaymentTransaction transaction) {
        return new TransactionResponse(transaction.getId(), transaction.getPaymentId(), transaction.getReference(),
                transaction.getType(), transaction.getStatus(), transaction.getAmount(), transaction.getCurrency(),
                transaction.getCreatedAt());
    }
}
