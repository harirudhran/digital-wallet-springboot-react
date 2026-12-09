package com.payvault.wallet.service;

import com.payvault.wallet.dto.DepositRequest;
import com.payvault.wallet.dto.PageResponse;
import com.payvault.wallet.dto.TransactionResponse;
import com.payvault.wallet.dto.TransferRequest;
import com.payvault.wallet.dto.WalletResponse;
import com.payvault.wallet.entity.TransactionStatus;
import com.payvault.wallet.entity.TransactionType;
import com.payvault.wallet.entity.User;
import com.payvault.wallet.entity.Wallet;
import com.payvault.wallet.entity.WalletTransaction;
import com.payvault.wallet.exception.BadRequestException;
import com.payvault.wallet.exception.InsufficientBalanceException;
import com.payvault.wallet.exception.ResourceNotFoundException;
import com.payvault.wallet.repository.UserRepository;
import com.payvault.wallet.repository.WalletRepository;
import com.payvault.wallet.repository.WalletTransactionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WalletService {

    private static final int MAX_PAGE_SIZE = 50;

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;

    @Transactional(readOnly = true)
    public WalletResponse getWallet(String email) {
        Wallet wallet = walletRepository.findByUserEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found"));
        return new WalletResponse(wallet.getId(), wallet.getBalance());
    }

    @Transactional
    public TransactionResponse deposit(String email, DepositRequest request) {
        BigDecimal amount = normalize(request.amount());

        User user = findUser(email, "User not found");
        Long walletId = findWalletId(user);
        Wallet wallet = lockWallets(walletId).get(walletId);

        wallet.setBalance(wallet.getBalance().add(amount));

        WalletTransaction tx = new WalletTransaction();
        tx.setToWallet(wallet);              // no sender: money comes from outside
        tx.setAmount(amount);
        tx.setType(TransactionType.DEPOSIT);
        tx.setStatus(TransactionStatus.SUCCESS);
        walletTransactionRepository.save(tx);

        return toResponse(tx, wallet.getId());
    }

    @Transactional
    public TransactionResponse transfer(String senderEmail, TransferRequest request) {
        BigDecimal amount = normalize(request.amount());
        String receiverEmail = request.receiverEmail().trim().toLowerCase();

        if (senderEmail.equalsIgnoreCase(receiverEmail)) {
            throw new BadRequestException("You cannot send money to yourself");
        }

        User sender = findUser(senderEmail, "Sender not found");
        User receiver = findUser(receiverEmail, "Receiver not found");
        Long senderWalletId = findWalletId(sender);
        Long receiverWalletId = findWalletId(receiver);

        // Lock both wallets in ascending id order, whoever is sending
        Map<Long, Wallet> locked = lockWallets(senderWalletId, receiverWalletId);
        Wallet from = locked.get(senderWalletId);
        Wallet to = locked.get(receiverWalletId);

        if (from.getBalance().compareTo(amount) < 0) {
            throw new InsufficientBalanceException();   // rolls everything back
        }

        from.setBalance(from.getBalance().subtract(amount));
        to.setBalance(to.getBalance().add(amount));

        WalletTransaction tx = new WalletTransaction();
        tx.setFromWallet(from);
        tx.setToWallet(to);
        tx.setAmount(amount);
        tx.setType(TransactionType.TRANSFER);
        tx.setStatus(TransactionStatus.SUCCESS);
        walletTransactionRepository.save(tx);

        return toResponse(tx, from.getId());
    }

    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> getTransactions(String email, int page, int size) {
        Wallet wallet = walletRepository.findByUserEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found"));

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        Page<WalletTransaction> result = walletTransactionRepository
                .findHistory(wallet.getId(), PageRequest.of(safePage, safeSize));

        return PageResponse.from(result.map(tx -> toResponse(tx, wallet.getId())));
    }

    // ---------- helpers ----------

    private BigDecimal normalize(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.UNNECESSARY);   // validation already limits to 2 decimals
    }

    private User findUser(String email, String message) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(message));
    }

    private Long findWalletId(User user) {
        return walletRepository.findIdByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found"));
    }

    private Map<Long, Wallet> lockWallets(Long... walletIds) {
        var sortedIds = Arrays.stream(walletIds).sorted().toList();
        return walletRepository.lockAllByIds(sortedIds).stream()
                .collect(Collectors.toMap(Wallet::getId, Function.identity()));
    }

    private TransactionResponse toResponse(WalletTransaction tx, Long viewerWalletId) {
        Wallet from = tx.getFromWallet();
        Wallet to = tx.getToWallet();

        boolean debit = from != null && from.getId().equals(viewerWalletId);
        Wallet other = debit ? to : from;
        String counterpartyEmail = other == null ? null : other.getUser().getEmail();

        return new TransactionResponse(tx.getReference(), tx.getType(), tx.getStatus(),
                debit ? "DEBIT" : "CREDIT", tx.getAmount(), counterpartyEmail, tx.getCreatedAt());
    }
}