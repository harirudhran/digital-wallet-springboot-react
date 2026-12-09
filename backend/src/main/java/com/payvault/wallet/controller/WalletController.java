package com.payvault.wallet.controller;

import com.payvault.wallet.dto.DepositRequest;
import com.payvault.wallet.dto.PageResponse;
import com.payvault.wallet.dto.TransactionResponse;
import com.payvault.wallet.dto.TransferRequest;
import com.payvault.wallet.dto.WalletResponse;
import com.payvault.wallet.service.WalletService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/wallet")
@RequiredArgsConstructor
public class WalletController {

    private final WalletService walletService;

    @GetMapping
    public WalletResponse getWallet(Authentication authentication) {
        return walletService.getWallet(authentication.getName());
    }

    @PostMapping("/deposit")
    public ResponseEntity<TransactionResponse> deposit(Authentication authentication,
                                                       @Valid @RequestBody DepositRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(walletService.deposit(authentication.getName(), request));
    }

    @PostMapping("/transfer")
    public ResponseEntity<TransactionResponse> transfer(Authentication authentication,
                                                        @Valid @RequestBody TransferRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(walletService.transfer(authentication.getName(), request));
    }

    @GetMapping("/transactions")
    public PageResponse<TransactionResponse> transactions(
            Authentication authentication,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size) {
        return walletService.getTransactions(authentication.getName(), page, size);
    }
}