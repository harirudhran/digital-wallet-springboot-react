package com.payvault.wallet;

import static org.junit.jupiter.api.Assertions.*;

import com.payvault.wallet.entity.User;
import com.payvault.wallet.entity.Wallet;
import com.payvault.wallet.repository.UserRepository;
import com.payvault.wallet.repository.WalletRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional   // each test rolls back, so your tables stay clean
class RepositorySmokeTest {

    @Autowired UserRepository userRepo;
    @Autowired WalletRepository walletRepo;
    @Autowired EntityManager em;

    private User newUser(String email) {
        User u = new User();
        u.setFullName("Test User");
        u.setEmail(email);
        u.setPasswordHash("not-a-real-hash");
        return u;
    }

    @Test
    void saveUserWithWalletAndReadItBack() {
        User user = userRepo.save(newUser("test@example.com"));
        Wallet wallet = new Wallet();
        wallet.setUser(user);
        walletRepo.save(wallet);

        em.flush();   // send the SQL to MySQL now
        em.clear();   // forget cached objects so the next read really hits MySQL

        Wallet found = walletRepo.findByUserId(user.getId()).orElseThrow();
        assertEquals(0, found.getBalance().compareTo(BigDecimal.ZERO));
        assertTrue(userRepo.existsByEmail("test@example.com"));
    }

    @Test
    void duplicateEmailIsRejected() {
        userRepo.saveAndFlush(newUser("dup@example.com"));
        assertThrows(DataIntegrityViolationException.class,
                () -> userRepo.saveAndFlush(newUser("dup@example.com")));
    }
}