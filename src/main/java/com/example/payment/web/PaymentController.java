package com.example.payment.web;

import com.example.payment.dto.CreatePaymentRequest;
import com.example.payment.dto.RefundRequest;
import com.example.payment.model.Payment;
import com.example.payment.model.Refund;
import com.example.payment.service.PaymentService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Payment create(@Valid @RequestBody CreatePaymentRequest request,
                          @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return paymentService.createPayment(request, idempotencyKey);
    }

    @GetMapping
    public List<Payment> list(@RequestParam(required = false) String customerId) {
        return paymentService.listPayments(customerId);
    }

    @GetMapping("/{id}")
    public Payment get(@PathVariable String id) {
        return paymentService.getPayment(id);
    }

    @PostMapping("/{id}/capture")
    public Payment capture(@PathVariable String id) {
        return paymentService.capturePayment(id);
    }

    @PostMapping("/{id}/cancel")
    public Payment cancel(@PathVariable String id) {
        return paymentService.cancelPayment(id);
    }

    @PostMapping("/{id}/refunds")
    @ResponseStatus(HttpStatus.CREATED)
    public Refund refund(@PathVariable String id, @Valid @RequestBody RefundRequest request) {
        return paymentService.refundPayment(id, request.amount(), request.reason());
    }
}
