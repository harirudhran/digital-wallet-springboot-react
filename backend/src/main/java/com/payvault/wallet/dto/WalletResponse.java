package com.payvault.wallet.dto;

import java.math.BigDecimal;

public record WalletResponse(Long walletId, BigDecimal balance) {
}