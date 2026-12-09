package com.payvault.wallet;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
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
@Transactional   // rolled back after each test
class WalletApiTest {

    @Autowired MockMvc mockMvc;

    @DynamicPropertySource
    static void jwtProperties(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret", () -> Base64.getEncoder().encodeToString(
                "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8)));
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

    @Test
    void depositThenBalanceShowsTheMoney() throws Exception {
        String token = registerAndGetToken("wallet.one@example.com");

        authedPost("/api/wallet/deposit", token, "{\"amount\":150.50}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("DEPOSIT"))
                .andExpect(jsonPath("$.direction").value("CREDIT"));

        authedGet("/api/wallet", token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(150.5));
    }

    @Test
    void transferMovesMoneyAndAppearsInHistory() throws Exception {
        String alice = registerAndGetToken("alice.api@example.com");
        String bob = registerAndGetToken("bob.api@example.com");
        authedPost("/api/wallet/deposit", alice, "{\"amount\":100.00}").andExpect(status().isCreated());

        authedPost("/api/wallet/transfer", alice,
                "{\"receiverEmail\":\"bob.api@example.com\",\"amount\":40.00}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.direction").value("DEBIT"))
                .andExpect(jsonPath("$.counterpartyEmail").value("bob.api@example.com"));

        authedGet("/api/wallet", alice).andExpect(jsonPath("$.balance").value(60.0));
        authedGet("/api/wallet", bob).andExpect(jsonPath("$.balance").value(40.0));

        authedGet("/api/wallet/transactions", bob)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].direction").value("CREDIT"))
                .andExpect(jsonPath("$.content[0].counterpartyEmail").value("alice.api@example.com"));
    }

    @Test
    void invalidRequestsAreRejected() throws Exception {
        String alice = registerAndGetToken("alice.bad@example.com");
        registerAndGetToken("bob.bad@example.com");

        // not enough money
        authedPost("/api/wallet/transfer", alice,
                "{\"receiverEmail\":\"bob.bad@example.com\",\"amount\":10.00}")
                .andExpect(status().isBadRequest());
        // to yourself
        authedPost("/api/wallet/transfer", alice,
                "{\"receiverEmail\":\"alice.bad@example.com\",\"amount\":10.00}")
                .andExpect(status().isBadRequest());
        // unknown receiver
        authedPost("/api/wallet/transfer", alice,
                "{\"receiverEmail\":\"nobody@example.com\",\"amount\":10.00}")
                .andExpect(status().isNotFound());
        // negative deposit
        authedPost("/api/wallet/deposit", alice, "{\"amount\":-5}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.amount").exists());
        // no token
        mockMvc.perform(get("/api/wallet")).andExpect(status().isUnauthorized());
    }
}