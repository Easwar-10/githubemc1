package com.example.payment.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record Refund(String id, String paymentId, BigDecimal amount, String reason, Instant createdAt) {

    public static Refund of(String paymentId, BigDecimal amount, String reason) {
        String id = "re_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        return new Refund(id, paymentId, amount, reason, Instant.now());
    }
}
