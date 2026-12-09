package com.payvault.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.payvault.wallet.dto.DepositRequest;
import com.payvault.wallet.dto.TransactionResponse;
import com.payvault.wallet.dto.TransferRequest;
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
import com.payvault.wallet.service.WalletService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WalletServiceTest {

    @Mock UserRepository userRepository;
    @Mock WalletRepository walletRepository;
    @Mock WalletTransactionRepository walletTransactionRepository;
    @InjectMocks WalletService walletService;

    private User user(long id, String email) {
        User u = new User();
        u.setId(id);
        u.setEmail(email);
        u.setFullName("User " + id);
        return u;
    }

    private Wallet wallet(long id, User owner, String balance) {
        Wallet w = new Wallet();
        w.setId(id);
        w.setUser(owner);
        w.setBalance(new BigDecimal(balance));
        return w;
    }

    /** Alice (user 1) and Bob (user 2) with the given wallet ids and balances; returns {aliceWallet, bobWallet}. */
    private Wallet[] givenAliceAndBob(long aliceWalletId, String aliceBalance,
                                      long bobWalletId, String bobBalance) {
        User alice = user(1, "alice@example.com");
        User bob = user(2, "bob@example.com");
        Wallet aliceWallet = wallet(aliceWalletId, alice, aliceBalance);
        Wallet bobWallet = wallet(bobWalletId, bob, bobBalance);

        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(alice));
        when(userRepository.findByEmail("bob@example.com")).thenReturn(Optional.of(bob));
        when(walletRepository.findIdByUserId(1L)).thenReturn(Optional.of(aliceWalletId));
        when(walletRepository.findIdByUserId(2L)).thenReturn(Optional.of(bobWalletId));

        List<Long> sortedIds = Stream.of(aliceWalletId, bobWalletId).sorted().toList();
        when(walletRepository.lockAllByIds(sortedIds)).thenReturn(List.of(aliceWallet, bobWallet));
        return new Wallet[] {aliceWallet, bobWallet};
    }

    @Test
    void transferMovesMoneyAndRecordsTransaction() {
        Wallet[] w = givenAliceAndBob(10, "100.00", 20, "5.00");

        TransactionResponse response = walletService.transfer("alice@example.com",
                new TransferRequest("bob@example.com", new BigDecimal("30.00")));

        assertThat(w[0].getBalance()).isEqualByComparingTo("70.00");
        assertThat(w[1].getBalance()).isEqualByComparingTo("35.00");
        assertThat(response.direction()).isEqualTo("DEBIT");
        assertThat(response.counterpartyEmail()).isEqualTo("bob@example.com");
        verify(walletTransactionRepository).save(any(WalletTransaction.class));
    }

    @Test
    void transferFailsWhenBalanceIsTooLow() {
        Wallet[] w = givenAliceAndBob(10, "10.00", 20, "5.00");

        assertThatThrownBy(() -> walletService.transfer("alice@example.com",
                new TransferRequest("bob@example.com", new BigDecimal("50.00"))))
                .isInstanceOf(InsufficientBalanceException.class);

        assertThat(w[0].getBalance()).isEqualByComparingTo("10.00");
        assertThat(w[1].getBalance()).isEqualByComparingTo("5.00");
        verify(walletTransactionRepository, never()).save(any());
    }

    @Test
    void walletsAreLockedInAscendingIdOrderEvenWhenSenderHasTheLargerId() {
        // Alice's wallet id (20) is larger than Bob's (10)
        givenAliceAndBob(20, "100.00", 10, "0.00");

        walletService.transfer("alice@example.com",
                new TransferRequest("bob@example.com", new BigDecimal("10.00")));

        verify(walletRepository).lockAllByIds(List.of(10L, 20L));
    }

    @Test
    void depositIncreasesBalanceAndRecordsTransaction() {
        User alice = user(1, "alice@example.com");
        Wallet aliceWallet = wallet(10, alice, "20.00");
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(alice));
        when(walletRepository.findIdByUserId(1L)).thenReturn(Optional.of(10L));
        when(walletRepository.lockAllByIds(List.of(10L))).thenReturn(List.of(aliceWallet));

        TransactionResponse response = walletService.deposit("alice@example.com",
                new DepositRequest(new BigDecimal("55.50")));

        assertThat(aliceWallet.getBalance()).isEqualByComparingTo("75.50");
        assertThat(response.type()).isEqualTo(TransactionType.DEPOSIT);
        assertThat(response.direction()).isEqualTo("CREDIT");
        assertThat(response.counterpartyEmail()).isNull();
        verify(walletTransactionRepository).save(any(WalletTransaction.class));
    }

    @Test
    void cannotSendMoneyToYourself() {
        assertThatThrownBy(() -> walletService.transfer("alice@example.com",
                new TransferRequest("ALICE@example.com", new BigDecimal("10.00"))))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(userRepository, walletRepository, walletTransactionRepository);
    }

    @Test
    void unknownReceiverIsRejected() {
        when(userRepository.findByEmail("alice@example.com"))
                .thenReturn(Optional.of(user(1, "alice@example.com")));
        when(userRepository.findByEmail("ghost@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> walletService.transfer("alice@example.com",
                new TransferRequest("ghost@example.com", new BigDecimal("10.00"))))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Receiver");

        verify(walletTransactionRepository, never()).save(any());
    }
}