package com.example.payment.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class Payment {

    private final String id;
    private final BigDecimal amount;
    private final String currency;
    private final String customerId;
    private final String paymentMethod;
    private final String description;
    private final Instant createdAt;
    private final List<Refund> refunds = new ArrayList<>();
    private PaymentStatus status = PaymentStatus.PENDING;
    private BigDecimal refundedAmount = BigDecimal.ZERO;
    private String failureReason;
    private Instant updatedAt;

    public Payment(BigDecimal amount, String currency, String customerId, String paymentMethod, String description) {
        this.id = "pay_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        this.amount = amount;
        this.currency = currency;
        this.customerId = customerId;
        this.paymentMethod = paymentMethod;
        this.description = description;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public BigDecimal getRefundableAmount() {
        return amount.subtract(refundedAmount);
    }

    public void markAuthorized() {
        transition(PaymentStatus.AUTHORIZED);
    }

    public void markCaptured() {
        transition(PaymentStatus.CAPTURED);
    }

    public void markCancelled() {
        transition(PaymentStatus.CANCELLED);
    }

    public void markFailed(String reason) {
        this.failureReason = reason;
        transition(PaymentStatus.FAILED);
    }

    public void addRefund(Refund refund) {
        refunds.add(refund);
        refundedAmount = refundedAmount.add(refund.amount());
        transition(getRefundableAmount().signum() == 0 ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED);
    }

    private void transition(PaymentStatus next) {
        this.status = next;
        this.updatedAt = Instant.now();
    }

    public String getId() { return id; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getCustomerId() { return customerId; }
    public String getPaymentMethod() { return paymentMethod; }
    public String getDescription() { return description; }
    public PaymentStatus getStatus() { return status; }
    public BigDecimal getRefundedAmount() { return refundedAmount; }
    public String getFailureReason() { return failureReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public List<Refund> getRefunds() { return Collections.unmodifiableList(refunds); }
}
