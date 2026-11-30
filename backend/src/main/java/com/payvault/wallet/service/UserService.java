package com.payvault.wallet.service;

import com.payvault.wallet.dto.UserResponse;
import com.payvault.wallet.entity.User;
import com.payvault.wallet.exception.ResourceNotFoundException;
import com.payvault.wallet.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

    public UserResponse getProfile(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return new UserResponse(user.getId(), user.getFullName(),
                user.getEmail(), user.getCreatedAt());
    }
}