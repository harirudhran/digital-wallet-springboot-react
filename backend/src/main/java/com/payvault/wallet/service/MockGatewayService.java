package com.payvault.wallet.service;

import com.payvault.wallet.config.PaymentProperties;
import com.payvault.wallet.dto.MockOutcome;
import com.payvault.wallet.dto.PaymentOrderResponse;
import com.payvault.wallet.dto.WebhookEvent;
import com.payvault.wallet.security.HmacSigner;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * Stands in for Stripe/Razorpay in development. It does what a real gateway does after a
 * customer pays: it sends a signed event to the webhook handler. Disabled in production.
 */
@Service
@ConditionalOnProperty(name = "app.payments.mock-gateway-enabled", havingValue = "true")
@RequiredArgsConstructor
public class MockGatewayService {

    private final PaymentService paymentService;
    private final PaymentProperties properties;
    private final JsonMapper jsonMapper;

    public PaymentOrderResponse pay(String email, String orderId, MockOutcome outcome) {
        PaymentOrderResponse order = paymentService.getOrder(email, orderId);   // owner only

        String type = outcome == MockOutcome.SUCCESS
                ? WebhookEvent.PAYMENT_SUCCEEDED : WebhookEvent.PAYMENT_FAILED;
        WebhookEvent event = new WebhookEvent(type, order.orderId(),
                "pay_" + UUID.randomUUID().toString().replace("-", ""),
                order.amount(), Instant.now().getEpochSecond());

        String body = jsonMapper.writeValueAsString(event);
        String signature = HmacSigner.sign(properties.webhookSecret(), body);

        // A real gateway would POST this to /api/payments/webhook over HTTP.
        // Here we call the same handler directly.
        paymentService.handleWebhook(body, signature);

        return paymentService.getOrder(email, orderId);
    }
}