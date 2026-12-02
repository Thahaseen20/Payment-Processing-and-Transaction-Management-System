package com.example.payment.controller;

import com.example.payment.api.AuditLogResponse;
import com.example.payment.api.CreatePaymentRequest;
import com.example.payment.api.PaymentResponse;
import com.example.payment.api.TransactionResponse;
import com.example.payment.api.UpdatePaymentStatusRequest;
import com.example.payment.service.PaymentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;
import java.util.UUID;

@Validated
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<PaymentResponse> createPayment(
            @Valid @RequestBody CreatePaymentRequest request,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 128) String idempotencyKey,
            UriComponentsBuilder uriBuilder) {
        var result = paymentService.createPayment(request, idempotencyKey);
        var response = PaymentResponse.from(result.payment());
        var location = uriBuilder.path("/api/payments/{id}").buildAndExpand(result.payment().getId()).toUri();
        return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .location(location)
                .body(response);
    }

    @GetMapping("/{paymentId}")
    public PaymentResponse getPayment(@PathVariable UUID paymentId) {
        return PaymentResponse.from(paymentService.getPayment(paymentId));
    }

    @GetMapping("/{paymentId}/transactions")
    public List<TransactionResponse> getTransactions(@PathVariable UUID paymentId) {
        return paymentService.getTransactions(paymentId).stream().map(TransactionResponse::from).toList();
    }

    @GetMapping("/{paymentId}/audit")
    public List<AuditLogResponse> getAuditLogs(@PathVariable UUID paymentId) {
        return paymentService.getAuditLogs(paymentId).stream().map(AuditLogResponse::from).toList();
    }

    @PatchMapping("/{paymentId}/status")
    public PaymentResponse updateStatus(@PathVariable UUID paymentId,
                                        @Valid @RequestBody UpdatePaymentStatusRequest request) {
        return PaymentResponse.from(paymentService.updateStatus(paymentId, request.status()));
    }

    @PostMapping("/{paymentId}/refund")
    public ResponseEntity<PaymentResponse> refundPayment(
            @PathVariable UUID paymentId,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 128) String idempotencyKey) {
        var result = paymentService.refundPayment(paymentId, idempotencyKey);
        var status = result.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(PaymentResponse.from(result.payment()));
    }
}
