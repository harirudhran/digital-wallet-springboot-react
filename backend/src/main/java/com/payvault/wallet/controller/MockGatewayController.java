package com.payvault.wallet.controller;

import com.payvault.wallet.dto.MockPaymentRequest;
import com.payvault.wallet.dto.PaymentOrderResponse;
import com.payvault.wallet.service.MockGatewayService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/mock-gateway")
@ConditionalOnProperty(name = "app.payments.mock-gateway-enabled", havingValue = "true")
@RequiredArgsConstructor
public class MockGatewayController {

    private final MockGatewayService mockGatewayService;

    @PostMapping("/orders/{orderId}/pay")
    public PaymentOrderResponse pay(Authentication authentication,
                                    @PathVariable("orderId") String orderId,
                                    @Valid @RequestBody MockPaymentRequest request) {
        return mockGatewayService.pay(authentication.getName(), orderId, request.outcome());
    }
}
