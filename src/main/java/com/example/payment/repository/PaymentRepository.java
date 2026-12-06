package com.example.payment.repository;

import com.example.payment.model.Payment;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Repository;

@Repository
public class PaymentRepository {

    private final Map<String, Payment> payments = new ConcurrentHashMap<>();
    private final Map<String, String> idempotencyKeys = new ConcurrentHashMap<>();

    public Payment save(Payment payment) {
        payments.put(payment.getId(), payment);
        return payment;
    }

    public Optional<Payment> findById(String id) {
        return Optional.ofNullable(payments.get(id));
    }

    public List<Payment> findAll(String customerId) {
        return payments.values().stream()
                .filter(p -> customerId == null || p.getCustomerId().equals(customerId))
                .toList();
    }

    public Optional<Payment> findByIdempotencyKey(String key) {
        return Optional.ofNullable(idempotencyKeys.get(key)).flatMap(this::findById);
    }

    public void saveIdempotencyKey(String key, String paymentId) {
        idempotencyKeys.put(key, paymentId);
    }
}
