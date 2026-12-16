package com.payvault.wallet.dto;

import com.payvault.wallet.entity.PaymentOrderStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentOrderResponse(
        String orderId,
        BigDecimal amount,
        PaymentOrderStatus status,
        LocalDateTime createdAt,
        LocalDateTime expiresAt,
        LocalDateTime paidAt) {
}