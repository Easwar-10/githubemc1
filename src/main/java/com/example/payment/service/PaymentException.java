package com.example.payment.service;

import org.springframework.http.HttpStatus;

public class PaymentException extends RuntimeException {

    private final HttpStatus status;

    public PaymentException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public static PaymentException badRequest(String message) {
        return new PaymentException(HttpStatus.BAD_REQUEST, message);
    }

    public static PaymentException conflict(String message) {
        return new PaymentException(HttpStatus.CONFLICT, message);
    }

    public HttpStatus getStatus() {
        return status;
    }
}
