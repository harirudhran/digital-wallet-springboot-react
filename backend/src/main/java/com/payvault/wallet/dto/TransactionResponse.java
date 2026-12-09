package com.payvault.wallet.dto;

import com.payvault.wallet.entity.TransactionStatus;
import com.payvault.wallet.entity.TransactionType;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TransactionResponse(
        String reference,
        TransactionType type,
        TransactionStatus status,
        String direction,          // CREDIT or DEBIT, from the caller's point of view
        BigDecimal amount,
        String counterpartyEmail,  // the other person; null for a deposit
        LocalDateTime createdAt) {
}