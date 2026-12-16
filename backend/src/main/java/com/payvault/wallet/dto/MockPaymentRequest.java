package com.payvault.wallet.dto;

import jakarta.validation.constraints.NotNull;

public record MockPaymentRequest(@NotNull(message = "Outcome is required") MockOutcome outcome) {
}