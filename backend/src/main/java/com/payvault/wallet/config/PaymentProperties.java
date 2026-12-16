package com.payvault.wallet.config;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.payments")
public record PaymentProperties(
        String webhookSecret,
        BigDecimal maxOrderAmount,
        BigDecimal maxDailyTopUp,
        long orderTtlMinutes) {

    public PaymentProperties {
        if (webhookSecret == null || webhookSecret.startsWith("${") || webhookSecret.length() < 32) {
            throw new IllegalStateException(
                    "app.payments.webhook-secret is missing or shorter than 32 characters. "
                            + "Set the PAYMENT_WEBHOOK_SECRET environment variable.");
        }
    }
}