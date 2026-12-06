package com.example.payment.gateway;

import java.math.BigDecimal;

public interface PaymentGateway {

    GatewayResult authorize(String paymentMethod, BigDecimal amount, String currency);

    GatewayResult capture(String paymentId, BigDecimal amount);

    GatewayResult refund(String paymentId, BigDecimal amount);
}
