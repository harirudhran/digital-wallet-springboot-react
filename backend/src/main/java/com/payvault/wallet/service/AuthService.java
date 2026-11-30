package com.payvault.wallet.service;

import com.payvault.wallet.dto.AuthResponse;
import com.payvault.wallet.dto.LoginRequest;
import com.payvault.wallet.dto.RegisterRequest;
import com.payvault.wallet.entity.User;
import com.payvault.wallet.entity.Wallet;
import com.payvault.wallet.exception.EmailAlreadyExistsException;
import com.payvault.wallet.repository.UserRepository;
import com.payvault.wallet.repository.WalletRepository;
import com.payvault.wallet.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    @Transactional   // user and wallet are saved together, or not at all
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();

        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyExistsException();
        }

        User user = new User();
        user.setFullName(request.fullName().trim());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        userRepository.save(user);

        Wallet wallet = new Wallet();   // starts with a zero balance
        wallet.setUser(user);
        walletRepository.save(wallet);

        return buildResponse(user);
    }

    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();

        // Throws BadCredentialsException if the email or password is wrong
        authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(email, request.password()));

        User user = userRepository.findByEmail(email).orElseThrow();
        return buildResponse(user);
    }

    private AuthResponse buildResponse(User user) {
        String token = jwtService.generateToken(user.getEmail());
        return new AuthResponse(token, "Bearer", jwtService.getExpirationSeconds(),
                user.getEmail(), user.getFullName());
    }
}