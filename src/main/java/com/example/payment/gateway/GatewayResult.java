package com.example.payment.gateway;

public record GatewayResult(boolean success, String message) {

    public static GatewayResult ok() {
        return new GatewayResult(true, null);
    }

    public static GatewayResult declined(String message) {
        return new GatewayResult(false, message);
    }
}
