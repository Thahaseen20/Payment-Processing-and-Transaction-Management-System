package com.example.payment.api;

import com.example.payment.model.PaymentAuditLog;
import com.example.payment.model.PaymentStatus;

import java.time.Instant;
import java.util.UUID;

public record AuditLogResponse(
        UUID id,
        UUID paymentId,
        PaymentStatus previousStatus,
        PaymentStatus newStatus,
        String details,
        Instant createdAt
) {
    public static AuditLogResponse from(PaymentAuditLog auditLog) {
        return new AuditLogResponse(auditLog.getId(), auditLog.getPaymentId(), auditLog.getPreviousStatus(),
                auditLog.getNewStatus(), auditLog.getDetails(), auditLog.getCreatedAt());
    }
}
