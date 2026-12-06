package com.example.payment.service;

import com.example.payment.dto.CreatePaymentRequest;
import com.example.payment.gateway.GatewayResult;
import com.example.payment.gateway.PaymentGateway;
import com.example.payment.model.Payment;
import com.example.payment.model.PaymentStatus;
import com.example.payment.model.Refund;
import com.example.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class PaymentService {

    static final Set<String> SUPPORTED_CURRENCIES = Set.of("USD", "EUR", "GBP", "INR", "JPY");

    private final PaymentGateway gateway;
    private final PaymentRepository repository;

    public PaymentService(PaymentGateway gateway, PaymentRepository repository) {
        this.gateway = gateway;
        this.repository = repository;
    }

    public synchronized Payment createPayment(CreatePaymentRequest request, String idempotencyKey) {
        if (idempotencyKey != null && idempotencyKey.isBlank()) {
            throw PaymentException.badRequest("Idempotency-Key must not be blank");
        }
        if (idempotencyKey != null) {
            var existing = repository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        String currency = request.currency().toUpperCase(Locale.ROOT);
        if (!SUPPORTED_CURRENCIES.contains(currency)) {
            throw PaymentException.badRequest("unsupported currency: " + currency);
        }
        validateScale(request.amount(), currency);

        Payment payment = new Payment(request.amount(), currency, request.customerId(),
                request.paymentMethod(), request.description() == null ? "" : request.description());

        GatewayResult auth = gateway.authorize(payment.getPaymentMethod(), payment.getAmount(), currency);
        if (!auth.success()) {
            payment.markFailed(auth.message());
        } else {
            payment.markAuthorized();
            if (request.capture() == null || request.capture()) {
                doCapture(payment);
            }
        }

        repository.save(payment);
        if (idempotencyKey != null) {
            repository.saveIdempotencyKey(idempotencyKey, payment.getId());
        }
        return payment;
    }

    public Payment getPayment(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new PaymentException(HttpStatus.NOT_FOUND, "payment not found: " + id));
    }

    public List<Payment> listPayments(String customerId) {
        return repository.findAll(customerId);
    }

    public synchronized Payment capturePayment(String id) {
        Payment payment = getPayment(id);
        requireStatus(payment, "capture", PaymentStatus.AUTHORIZED);
        doCapture(payment);
        return payment;
    }

    public synchronized Payment cancelPayment(String id) {
        Payment payment = getPayment(id);
        requireStatus(payment, "cancel", PaymentStatus.PENDING, PaymentStatus.AUTHORIZED);
        payment.markCancelled();
        return payment;
    }

    public synchronized Refund refundPayment(String id, BigDecimal amount, String reason) {
        Payment payment = getPayment(id);
        requireStatus(payment, "refund", PaymentStatus.CAPTURED, PaymentStatus.PARTIALLY_REFUNDED);
        validateScale(amount, payment.getCurrency());
        if (amount.compareTo(payment.getRefundableAmount()) > 0) {
            throw PaymentException.badRequest(
                    "refund amount exceeds refundable amount " + payment.getRefundableAmount());
        }
        GatewayResult result = gateway.refund(payment.getId(), amount);
        if (!result.success()) {
            throw new PaymentException(HttpStatus.BAD_GATEWAY, "refund failed: " + result.message());
        }
        Refund refund = Refund.of(payment.getId(), amount, reason == null ? "" : reason);
        payment.addRefund(refund);
        return refund;
    }

    private void doCapture(Payment payment) {
        GatewayResult result = gateway.capture(payment.getId(), payment.getAmount());
        if (result.success()) {
            payment.markCaptured();
        } else {
            payment.markFailed(result.message());
        }
    }

    private static void requireStatus(Payment payment, String action, PaymentStatus... allowed) {
        for (PaymentStatus status : allowed) {
            if (payment.getStatus() == status) {
                return;
            }
        }
        throw PaymentException.conflict(
                "cannot " + action + " payment in status " + payment.getStatus().name().toLowerCase(Locale.ROOT));
    }

    private static void validateScale(BigDecimal amount, String currency) {
        int places = Currency.getInstance(currency).getDefaultFractionDigits();
        if (amount.stripTrailingZeros().scale() > places) {
            throw PaymentException.badRequest(
                    "amount must have at most " + places + " decimal places for " + currency);
        }
    }
}
