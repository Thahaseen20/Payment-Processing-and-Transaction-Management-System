package com.example.payment.repository;

import com.example.payment.model.PaymentAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PaymentAuditLogRepository extends JpaRepository<PaymentAuditLog, UUID> {
    List<PaymentAuditLog> findByPaymentIdOrderByCreatedAtAsc(UUID paymentId);
}
