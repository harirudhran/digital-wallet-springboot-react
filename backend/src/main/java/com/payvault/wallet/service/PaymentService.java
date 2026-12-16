package com.payvault.wallet.service;

import com.payvault.wallet.config.PaymentProperties;
import com.payvault.wallet.dto.CreateOrderRequest;
import com.payvault.wallet.dto.DepositRequest;
import com.payvault.wallet.dto.PaymentOrderResponse;
import com.payvault.wallet.dto.WebhookEvent;
import com.payvault.wallet.entity.PaymentOrder;
import com.payvault.wallet.entity.PaymentOrderStatus;
import com.payvault.wallet.entity.Wallet;
import com.payvault.wallet.exception.BadRequestException;
import com.payvault.wallet.exception.InvalidSignatureException;
import com.payvault.wallet.exception.ResourceNotFoundException;
import com.payvault.wallet.repository.PaymentOrderRepository;
import com.payvault.wallet.repository.WalletRepository;
import com.payvault.wallet.security.HmacSigner;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final long WEBHOOK_TOLERANCE_SECONDS = 300;

    private final PaymentOrderRepository orderRepository;
    private final WalletRepository walletRepository;
    private final WalletService walletService;
    private final PaymentProperties properties;
    private final JsonMapper jsonMapper;

    @Transactional
    public PaymentOrderResponse createOrder(String email, CreateOrderRequest request) {
        BigDecimal amount = request.amount().setScale(2, RoundingMode.UNNECESSARY);
        if (amount.compareTo(properties.maxOrderAmount()) > 0) {
            throw new BadRequestException("Maximum top-up per payment is " + properties.maxOrderAmount());
        }

        Wallet wallet = walletRepository.findByUserEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found"));

        // Lock the wallet row: concurrent order requests are checked one at a time,
        // so two parallel requests cannot both slip under the daily cap
        walletRepository.lockAllByIds(List.of(wallet.getId()));

        LocalDateTime now = LocalDateTime.now();
        BigDecimal committed = orderRepository.sumCommitted(wallet.getId(), now.minusHours(24), now);
        if (committed == null) {
            committed = BigDecimal.ZERO;
        }
        if (committed.add(amount).compareTo(properties.maxDailyTopUp()) > 0) {
            throw new BadRequestException("Daily top-up limit of " + properties.maxDailyTopUp() + " reached");
        }

        PaymentOrder order = new PaymentOrder();
        order.setWallet(wallet);
        order.setAmount(amount);
        order.setStatus(PaymentOrderStatus.CREATED);
        order.setExpiresAt(now.plusMinutes(properties.orderTtlMinutes()));
        orderRepository.save(order);

        return toResponse(order);
    }

    @Transactional(readOnly = true)
    public PaymentOrderResponse getOrder(String email, String orderId) {
        // Someone else's order looks exactly like a missing one
        return orderRepository.findByOrderId(orderId)
                .filter(order -> order.getWallet().getUser().getEmail().equals(email))
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
    }

    /** Called for every provider event. The only place where a top-up can credit a wallet. */
    @Transactional
    public void handleWebhook(String rawBody, String signature) {
        if (!HmacSigner.matches(properties.webhookSecret(), rawBody, signature)) {
            log.warn("Rejected webhook with an invalid signature");
            throw new InvalidSignatureException();
        }

        WebhookEvent event = parse(rawBody);

        long ageSeconds = Math.abs(Instant.now().getEpochSecond() - event.timestamp());
        if (ageSeconds > WEBHOOK_TOLERANCE_SECONDS) {
            throw new BadRequestException("Webhook timestamp is outside the allowed window");
        }

        PaymentOrder order = orderRepository.findByOrderIdForUpdate(event.orderId())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        // Gateways deliver "at least once", so duplicates are normal: acknowledge and do nothing
        if (order.getStatus() != PaymentOrderStatus.CREATED) {
            return;
        }

        if (LocalDateTime.now().isAfter(order.getExpiresAt())) {
            order.setStatus(PaymentOrderStatus.EXPIRED);
            return;
        }

        String type = event.type() == null ? "" : event.type();
        switch (type) {
            case WebhookEvent.PAYMENT_FAILED -> order.setStatus(PaymentOrderStatus.FAILED);
            case WebhookEvent.PAYMENT_SUCCEEDED -> creditOrder(order, event);
            default -> log.info("Ignoring webhook event type '{}'", type);
        }
    }

    private void creditOrder(PaymentOrder order, WebhookEvent event) {
        if (event.amount() == null || order.getAmount().compareTo(event.amount()) != 0) {
            log.warn("Webhook amount does not match order {}", order.getOrderId());
            throw new BadRequestException("Paid amount does not match the order");
        }
        if (event.paymentId() == null || event.paymentId().isBlank()) {
            throw new BadRequestException("Missing payment id");
        }

        order.setStatus(PaymentOrderStatus.PAID);
        order.setProviderPaymentId(event.paymentId());
        order.setPaidAt(LocalDateTime.now());

        // Same locked, transactional deposit logic as before; now reachable only from here
        String email = order.getWallet().getUser().getEmail();
        walletService.deposit(email, new DepositRequest(order.getAmount()));
    }

    private WebhookEvent parse(String rawBody) {
        try {
            return jsonMapper.readValue(rawBody, WebhookEvent.class);
        } catch (RuntimeException e) {
            throw new BadRequestException("Malformed webhook payload");
        }
    }

    private PaymentOrderResponse toResponse(PaymentOrder order) {
        return new PaymentOrderResponse(order.getOrderId(), order.getAmount(), order.getStatus(),
                order.getCreatedAt(), order.getExpiresAt(), order.getPaidAt());
    }
}