package com.example.payment.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreatePaymentRequest(
        @NotNull @Positive @DecimalMax("1000000") BigDecimal amount,
        @NotBlank @Pattern(regexp = "[A-Za-z]{3}", message = "must be a 3-letter ISO currency code") String currency,
        @NotBlank @Size(max = 64) String customerId,
        @NotBlank @Size(max = 64) String paymentMethod,
        @Size(max = 255) String description,
        Boolean capture) {
}
