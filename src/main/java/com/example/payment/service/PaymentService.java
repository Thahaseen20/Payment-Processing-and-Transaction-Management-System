package com.example.payment.service;

import com.example.payment.api.CreatePaymentRequest;
import com.example.payment.exception.InvalidPaymentOperationException;
import com.example.payment.exception.PaymentNotFoundException;
import com.example.payment.model.Payment;
import com.example.payment.model.PaymentAuditLog;
import com.example.payment.model.PaymentStatus;
import com.example.payment.model.PaymentTransaction;
import com.example.payment.model.TransactionType;
import com.example.payment.repository.PaymentAuditLogRepository;
import com.example.payment.repository.PaymentRepository;
import com.example.payment.repository.PaymentTransactionRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentTransactionRepository transactionRepository;
    private final PaymentAuditLogRepository auditLogRepository;

    public PaymentService(PaymentRepository paymentRepository, PaymentTransactionRepository transactionRepository,
                          PaymentAuditLogRepository auditLogRepository) {
        this.paymentRepository = paymentRepository;
        this.transactionRepository = transactionRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public CreatePaymentResult createPayment(CreatePaymentRequest request, String idempotencyKey) {
        return paymentRepository.findByIdempotencyKey(idempotencyKey)
                .map(payment -> {
                    if (payment.getAmount().compareTo(request.amount()) != 0
                            || !payment.getCurrency().equals(request.currency())
                            || !java.util.Objects.equals(payment.getDescription(), request.description())) {
                        throw new InvalidPaymentOperationException(
                                "Idempotency key has already been used with a different payment request");
                    }
                    return new CreatePaymentResult(payment, true);
                })
                .orElseGet(() -> {
                    Payment payment = paymentRepository.saveAndFlush(new Payment(
                            request.amount(), request.currency(), request.description(), idempotencyKey));
                    transactionRepository.save(new PaymentTransaction(payment.getId(), TransactionType.PAYMENT,
                            PaymentStatus.PENDING, payment.getAmount(), payment.getCurrency(), idempotencyKey));
                    auditLogRepository.save(new PaymentAuditLog(payment.getId(), null, PaymentStatus.PENDING,
                            "Payment created and awaiting simulated processing"));
                    return new CreatePaymentResult(payment, false);
                });
    }

    @Transactional(readOnly = true)
    public Payment getPayment(UUID paymentId) {
        return paymentRepository.findById(paymentId).orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }

    @Transactional(readOnly = true)
    public List<PaymentTransaction> getTransactions(UUID paymentId) {
        getPayment(paymentId);
        return transactionRepository.findByPaymentIdOrderByCreatedAtAsc(paymentId);
    }

    @Transactional(readOnly = true)
    public List<PaymentAuditLog> getAuditLogs(UUID paymentId) {
        getPayment(paymentId);
        return auditLogRepository.findByPaymentIdOrderByCreatedAtAsc(paymentId);
    }

    @Transactional
    public Payment updateStatus(UUID paymentId, PaymentStatus newStatus) {
        Payment payment = getPayment(paymentId);
        if (newStatus != PaymentStatus.SUCCEEDED && newStatus != PaymentStatus.FAILED) {
            throw new InvalidPaymentOperationException("Status can only be updated to SUCCEEDED or FAILED");
        }
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new InvalidPaymentOperationException("Only a PENDING payment can change to a processing result");
        }

        PaymentStatus previousStatus = payment.getStatus();
        payment.updateStatus(newStatus);
        transactionRepository.findByPaymentIdAndType(payment.getId(), TransactionType.PAYMENT)
                .orElseThrow(() -> new IllegalStateException("Payment transaction record is missing"))
                .updateStatus(newStatus);
        auditLogRepository.save(new PaymentAuditLog(payment.getId(), previousStatus, newStatus,
                "Payment status updated"));
        return payment;
    }

    @Transactional
    public RefundResult refundPayment(UUID paymentId, String idempotencyKey) {
        var existingTransaction = transactionRepository.findByIdempotencyKey(idempotencyKey);
        if (existingTransaction.isPresent()) {
            PaymentTransaction transaction = existingTransaction.get();
            if (transaction.getType() != TransactionType.REFUND || !transaction.getPaymentId().equals(paymentId)) {
                throw new InvalidPaymentOperationException("Idempotency key has already been used for another operation");
            }
            return new RefundResult(getPayment(paymentId), transaction, true);
        }

        Payment payment = getPayment(paymentId);
        if (payment.getStatus() != PaymentStatus.SUCCEEDED) {
            throw new InvalidPaymentOperationException("Only a SUCCEEDED payment can be refunded");
        }

        PaymentStatus previousStatus = payment.getStatus();
        payment.updateStatus(PaymentStatus.REFUNDED);
        PaymentTransaction refundTransaction = transactionRepository.saveAndFlush(new PaymentTransaction(
                payment.getId(), TransactionType.REFUND, PaymentStatus.SUCCEEDED, payment.getAmount(),
                payment.getCurrency(), idempotencyKey));
        auditLogRepository.save(new PaymentAuditLog(payment.getId(), previousStatus, PaymentStatus.REFUNDED,
                "Full refund simulated"));
        return new RefundResult(payment, refundTransaction, false);
    }

    public record CreatePaymentResult(Payment payment, boolean replayed) {
    }

    public record RefundResult(Payment payment, PaymentTransaction transaction, boolean replayed) {
    }
}
