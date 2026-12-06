package com.example.payment.gateway;

import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/** Simulated processor: payment methods starting with "fail_" are declined. */
@Component
public class MockPaymentGateway implements PaymentGateway {

    @Override
    public GatewayResult authorize(String paymentMethod, BigDecimal amount, String currency) {
        return paymentMethod.startsWith("fail_") ? GatewayResult.declined("card_declined") : GatewayResult.ok();
    }

    @Override
    public GatewayResult capture(String paymentId, BigDecimal amount) {
        return GatewayResult.ok();
    }

    @Override
    public GatewayResult refund(String paymentId, BigDecimal amount) {
        return GatewayResult.ok();
    }
}
