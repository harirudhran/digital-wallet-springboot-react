package com.payvault.wallet;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.payvault.wallet.repository.PaymentOrderRepository;
import com.payvault.wallet.security.HmacSigner;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional   // every test rolls back
class PaymentFlowTest {

    private static final String WEBHOOK_SECRET = "test-webhook-secret-0123456789abcdef0123456789";

    @Autowired MockMvc mockMvc;
    @Autowired PaymentOrderRepository orderRepository;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret", () -> Base64.getEncoder().encodeToString(
                "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8)));
        registry.add("app.payments.webhook-secret", () -> WEBHOOK_SECRET);
        registry.add("app.payments.mock-gateway-enabled", () -> "true");
    }

    // ---------- helpers ----------

    private String uniqueEmail(String prefix) {
        return prefix + "." + UUID.randomUUID() + "@example.com";
    }

    private String registerAndGetToken(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Test User","email":"%s","password":"password123"}"""
                                .formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
    }

    private ResultActions authedPost(String url, String token, String json) throws Exception {
        return mockMvc.perform(post(url)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions authedGet(String url, String token) throws Exception {
        return mockMvc.perform(get(url).header("Authorization", "Bearer " + token));
    }

    private String createOrder(String token, String amount) throws Exception {
        MvcResult result = authedPost("/api/payments/orders", token, "{\"amount\":" + amount + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.orderId");
    }

    private String webhookBody(String type, String orderId, String amount, long timestamp) {
        return """
                {"type":"%s","orderId":"%s","paymentId":"pay_test_%s","amount":%s,"timestamp":%d}"""
                .formatted(type, orderId, UUID.randomUUID(), amount, timestamp);
    }

    private ResultActions sendWebhook(String body, String signature) throws Exception {
        return mockMvc.perform(post("/api/payments/webhook")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Payvault-Signature", signature)
                .content(body));
    }

    private ResultActions sendSignedWebhook(String body) throws Exception {
        return sendWebhook(body, HmacSigner.sign(WEBHOOK_SECRET, body));
    }

    // ---------- tests ----------

    @Test
    void paidOrderCreditsTheWalletExactlyOnce() throws Exception {
        String token = registerAndGetToken(uniqueEmail("pay"));
        String orderId = createOrder(token, "50.00");

        // creating an order moves no money
        authedGet("/api/wallet", token).andExpect(jsonPath("$.balance").value(0.0));

        authedPost("/api/mock-gateway/orders/" + orderId + "/pay", token, "{\"outcome\":\"SUCCESS\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));

        authedGet("/api/wallet", token).andExpect(jsonPath("$.balance").value(50.0));
        authedGet("/api/wallet/transactions", token)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].type").value("DEPOSIT"));
    }

    @Test
    void declinedPaymentDoesNotCreditTheWallet() throws Exception {
        String token = registerAndGetToken(uniqueEmail("declined"));
        String orderId = createOrder(token, "50.00");

        authedPost("/api/mock-gateway/orders/" + orderId + "/pay", token, "{\"outcome\":\"DECLINED\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));

        authedGet("/api/wallet", token).andExpect(jsonPath("$.balance").value(0.0));
    }

    @Test
    void webhookWithBadSignatureIsRejected() throws Exception {
        String token = registerAndGetToken(uniqueEmail("forged"));
        String orderId = createOrder(token, "50.00");
        String body = webhookBody("payment.succeeded", orderId, "50.00", Instant.now().getEpochSecond());

        sendWebhook(body, "not-a-valid-signature").andExpect(status().isUnauthorized());
        // signed with the wrong secret
        sendWebhook(body, HmacSigner.sign("some-other-secret-0123456789abcdef0123", body))
                .andExpect(status().isUnauthorized());

        authedGet("/api/wallet", token).andExpect(jsonPath("$.balance").value(0.0));
    }

    @Test
    void duplicateWebhookIsCreditedOnlyOnce() throws Exception {
        String token = registerAndGetToken(uniqueEmail("dup"));
        String orderId = createOrder(token, "50.00");
        String body = webhookBody("payment.succeeded", orderId, "50.00", Instant.now().getEpochSecond());

        sendSignedWebhook(body).andExpect(status().isOk());
        sendSignedWebhook(body).andExpect(status().isOk());   // the gateway retried

        authedGet("/api/wallet", token).andExpect(jsonPath("$.balance").value(50.0));
        authedGet("/api/wallet/transactions", token).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void webhookWithWrongAmountIsRejected() throws Exception {
        String token = registerAndGetToken(uniqueEmail("amount"));
        String orderId = createOrder(token, "50.00");
        String body = webhookBody("payment.succeeded", orderId, "500.00", Instant.now().getEpochSecond());

        sendSignedWebhook(body).andExpect(status().isBadRequest());

        authedGet("/api/wallet", token).andExpect(jsonPath("$.balance").value(0.0));
    }

    @Test
    void staleWebhookTimestampIsRejected() throws Exception {
        String token = registerAndGetToken(uniqueEmail("stale"));
        String orderId = createOrder(token, "50.00");
        long tenMinutesAgo = Instant.now().getEpochSecond() - 600;
        String body = webhookBody("payment.succeeded", orderId, "50.00", tenMinutesAgo);

        sendSignedWebhook(body).andExpect(status().isBadRequest());

        authedGet("/api/wallet", token).andExpect(jsonPath("$.balance").value(0.0));
    }

    @Test
    void expiredOrderIsNotCredited() throws Exception {
        String token = registerAndGetToken(uniqueEmail("expired"));
        String orderId = createOrder(token, "50.00");

        var order = orderRepository.findByOrderId(orderId).orElseThrow();
        order.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        orderRepository.saveAndFlush(order);

        String body = webhookBody("payment.succeeded", orderId, "50.00", Instant.now().getEpochSecond());
        sendSignedWebhook(body).andExpect(status().isOk());

        authedGet("/api/wallet", token).andExpect(jsonPath("$.balance").value(0.0));
        authedGet("/api/payments/orders/" + orderId, token)
                .andExpect(jsonPath("$.status").value("EXPIRED"));
    }

    @Test
    void perOrderAndDailyLimitsAreEnforced() throws Exception {
        String token = registerAndGetToken(uniqueEmail("limits"));

        createOrder(token, "10000.00");   // 10000 of the 25000 daily cap
        createOrder(token, "10000.00");   // 20000

        authedPost("/api/payments/orders", token, "{\"amount\":10000.00}")
                .andExpect(status().isBadRequest());   // would reach 30000
        authedPost("/api/payments/orders", token, "{\"amount\":10000.01}")
                .andExpect(status().isBadRequest());   // above the per-order maximum
        authedPost("/api/payments/orders", token, "{\"amount\":0.50}")
                .andExpect(status().isBadRequest());   // below the minimum
    }

    @Test
    void otherUsersCannotViewOrPayYourOrder() throws Exception {
        String owner = registerAndGetToken(uniqueEmail("owner"));
        String stranger = registerAndGetToken(uniqueEmail("stranger"));
        String orderId = createOrder(owner, "50.00");

        authedGet("/api/payments/orders/" + orderId, stranger).andExpect(status().isNotFound());
        authedPost("/api/mock-gateway/orders/" + orderId + "/pay", stranger, "{\"outcome\":\"SUCCESS\"}")
                .andExpect(status().isNotFound());
    }
}