package com.classpilot.shared.identity.application.service;

import com.classpilot.shared.identity.infrastructure.persistence.repository.UserCredentialRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PasswordManagementService {

    private final UserRepository userRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final PasswordEncoder passwordEncoder;

    public PasswordManagementService(
            UserRepository userRepository,
            UserCredentialRepository userCredentialRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.userCredentialRepository = userCredentialRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public boolean isPasswordChangeRequired(String userId) {
        return userRepository.findById(userId)
                .map(user -> user.mustChangePassword())
                .orElse(false);
    }

    @Transactional
    public void changeTemporaryPassword(String username, String newPassword) {
        var user = userRepository.findByUsername(username)
                .orElseThrow(() -> new AccessDeniedException("User account is unavailable"));
        if (!user.mustChangePassword()) {
            throw new AccessDeniedException("A temporary password change is not required");
        }
        if (newPassword == null || newPassword.length() < 8 || newPassword.length() > 72
                || newPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Password must be 8–72 characters and at most 72 UTF-8 bytes");
        }
        var credential = userCredentialRepository.findByUser_Id(user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Password credential is unavailable"));
        credential.changePasswordHash(passwordEncoder.encode(newPassword));
        user.completePasswordChange();
        userCredentialRepository.save(credential);
        userRepository.save(user);
    }
}
