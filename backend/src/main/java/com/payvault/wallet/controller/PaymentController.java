package com.payvault.wallet.controller;

import com.payvault.wallet.dto.CreateOrderRequest;
import com.payvault.wallet.dto.PaymentOrderResponse;
import com.payvault.wallet.service.PaymentService;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    public static final String SIGNATURE_HEADER = "X-Payvault-Signature";

    private final PaymentService paymentService;

    @PostMapping("/orders")
    public ResponseEntity<PaymentOrderResponse> createOrder(Authentication authentication,
                                                            @Valid @RequestBody CreateOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentService.createOrder(authentication.getName(), request));
    }

    @GetMapping("/orders/{orderId}")
    public PaymentOrderResponse getOrder(Authentication authentication,
                                         @PathVariable("orderId") String orderId) {
        return paymentService.getOrder(authentication.getName(), orderId);
    }

    // Public on purpose: the gateway has no JWT. The HMAC signature is its credential.
    // The body is taken as a raw String, because the signature covers the exact bytes.
    @PostMapping("/webhook")
    public Map<String, Boolean> webhook(
            @RequestBody String rawBody,
            @RequestHeader(name = SIGNATURE_HEADER, required = false) String signature) {
        paymentService.handleWebhook(rawBody, signature);
        return Map.of("received", true);
    }
}