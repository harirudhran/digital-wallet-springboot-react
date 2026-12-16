package com.payvault.wallet.dto;

import java.math.BigDecimal;

public record WebhookEvent(
        String type,
        String orderId,
        String paymentId,
        BigDecimal amount,
        long timestamp) {

    public static final String PAYMENT_SUCCEEDED = "payment.succeeded";
    public static final String PAYMENT_FAILED = "payment.failed";
}