package com.classpilot.shared.security;

import com.classpilot.shared.identity.domain.enums.UserStatus;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserCredentialRepository;
import java.util.Locale;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class RegisteredUserDetailsService implements UserDetailsService {

    private final UserCredentialRepository userCredentialRepository;

    public RegisteredUserDetailsService(UserCredentialRepository userCredentialRepository) {
        this.userCredentialRepository = userCredentialRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        String normalizedUsername = username.trim().toLowerCase(Locale.ROOT);
        var credential = userCredentialRepository.findByUser_Username(normalizedUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Invalid username or password"));
        var registeredUser = credential.getUser();

        return User.withUsername(registeredUser.getUsername())
                .password(credential.getPasswordHash())
                .authorities("ROLE_USER")
                .disabled(registeredUser.getStatus() != UserStatus.ACTIVE)
                .build();
    }
}
