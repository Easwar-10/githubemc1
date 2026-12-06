package com.example.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.payment.dto.CreatePaymentRequest;
import com.example.payment.gateway.MockPaymentGateway;
import com.example.payment.model.Payment;
import com.example.payment.model.PaymentStatus;
import com.example.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class PaymentServiceTest {

    private PaymentService service;

    @BeforeEach
    void setUp() {
        service = new PaymentService(new MockPaymentGateway(), new PaymentRepository());
    }

    private static CreatePaymentRequest request(String amount, String currency, String method, Boolean capture) {
        return new CreatePaymentRequest(new BigDecimal(amount), currency, "cus_1", method, "order", capture);
    }

    private Payment create(String amount) {
        return service.createPayment(request(amount, "usd", "card_visa", null), null);
    }

    @Test
    void createsAndCapturesByDefault() {
        Payment p = create("100.00");
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(p.getCurrency()).isEqualTo("USD");
    }

    @Test
    void authorizeThenCapture() {
        Payment p = service.createPayment(request("10", "EUR", "card_visa", false), null);
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.AUTHORIZED);
        assertThat(service.capturePayment(p.getId()).getStatus()).isEqualTo(PaymentStatus.CAPTURED);
    }

    @Test
    void declinedPaymentFails() {
        Payment p = service.createPayment(request("10", "USD", "fail_card", null), null);
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(p.getFailureReason()).isEqualTo("card_declined");
    }

    @Test
    void rejectsUnsupportedCurrencyAndBadScale() {
        assertThatThrownBy(() -> service.createPayment(request("10", "XYZ", "card", null), null))
                .isInstanceOf(PaymentException.class);
        assertThatThrownBy(() -> create("1.001")).hasMessageContaining("2 decimal places");
        assertThatThrownBy(() -> service.createPayment(request("0.5", "JPY", "card", null), null))
                .hasMessageContaining("0 decimal places");
        assertThat(service.createPayment(request("500.00", "JPY", "card", null), null).getStatus())
                .isEqualTo(PaymentStatus.CAPTURED);
    }

    @Test
    void idempotencyKeyReturnsOriginalPayment() {
        Payment a = service.createPayment(request("10", "USD", "card", null), "key-1");
        Payment b = service.createPayment(request("99", "USD", "card", null), "key-1");
        assertThat(b).isSameAs(a);
        assertThat(service.listPayments(null)).hasSize(1);
    }

    @Test
    void blankIdempotencyKeyRejected() {
        assertThatThrownBy(() -> service.createPayment(request("10", "USD", "card", null), " "))
                .hasMessageContaining("Idempotency-Key");
    }

    @Test
    void partialThenFullRefund() {
        Payment p = create("100.00");
        service.refundPayment(p.getId(), new BigDecimal("40"), "partial");
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
        service.refundPayment(p.getId(), new BigDecimal("60"), "rest");
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(p.getRefunds()).hasSize(2);
        assertThatThrownBy(() -> service.refundPayment(p.getId(), BigDecimal.ONE, null))
                .isInstanceOf(PaymentException.class);
    }

    @Test
    void overRefundRejected() {
        Payment p = create("100.00");
        assertThatThrownBy(() -> service.refundPayment(p.getId(), new BigDecimal("100.01"), null))
                .hasMessageContaining("exceeds refundable amount");
    }

    @Test
    void cancelOnlyBeforeCapture() {
        Payment authorized = service.createPayment(request("10", "USD", "card", false), null);
        assertThat(service.cancelPayment(authorized.getId()).getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        assertThatThrownBy(() -> service.capturePayment(authorized.getId()))
                .isInstanceOf(PaymentException.class);
        Payment captured = create("10");
        assertThatThrownBy(() -> service.cancelPayment(captured.getId()))
                .extracting(e -> ((PaymentException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void unknownPaymentIsNotFound() {
        assertThatThrownBy(() -> service.getPayment("pay_missing"))
                .extracting(e -> ((PaymentException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void listFiltersByCustomer() {
        service.createPayment(new CreatePaymentRequest(BigDecimal.TEN, "USD", "a", "card", null, null), null);
        service.createPayment(new CreatePaymentRequest(BigDecimal.TEN, "USD", "b", "card", null, null), null);
        assertThat(service.listPayments("a")).hasSize(1);
    }
}
