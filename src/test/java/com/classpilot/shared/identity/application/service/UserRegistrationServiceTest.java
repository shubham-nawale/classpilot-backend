package com.classpilot.shared.identity.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.classpilot.shared.identity.application.dto.RegisterUserRequest;
import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.domain.model.UserCredential;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserCredentialRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import com.classpilot.shared.security.SecurityProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class UserRegistrationServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserCredentialRepository userCredentialRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private UserRegistrationService userRegistrationService;

    @BeforeEach
    void setUp() {
        userRegistrationService = new UserRegistrationService(
                userRepository,
                userCredentialRepository,
                passwordEncoder,
                new SecurityProperties("configured-admin", "admin-password"));
    }

    @Test
    void registersActiveUserAndStoresOnlyEncodedPassword() {
        RegisterUserRequest request = new RegisterUserRequest(
                "  Alex.Morgan ",
                " Alex@School.edu ",
                " Alex Morgan ",
                "a-long-password");
        when(userRepository.saveAndFlush(any(User.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(passwordEncoder.encode("a-long-password")).thenReturn("bcrypt-hash");

        User registered = userRegistrationService.register(request);

        assertEquals("alex.morgan", registered.getUsername());
        assertEquals("alex@school.edu", registered.getEmail());
        assertEquals("Alex Morgan", registered.getDisplayName());
        assertEquals("ACTIVE", registered.getStatus().name());
        ArgumentCaptor<UserCredential> credentialCaptor = ArgumentCaptor.forClass(UserCredential.class);
        verify(userCredentialRepository).save(credentialCaptor.capture());
        assertEquals(registered, credentialCaptor.getValue().getUser());
        assertEquals("bcrypt-hash", credentialCaptor.getValue().getPasswordHash());
        assertNotEquals(request.password(), credentialCaptor.getValue().getPasswordHash());
        verify(passwordEncoder).encode(request.password());
    }

    @Test
    void rejectsDuplicateUsername() {
        when(userRepository.existsByUsername("existing")).thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> userRegistrationService.register(request("existing", "new@school.edu")));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(userRepository, never()).saveAndFlush(any());
        verify(userCredentialRepository, never()).save(any());
    }

    @Test
    void rejectsDuplicateEmail() {
        when(userRepository.existsByEmail("existing@school.edu")).thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> userRegistrationService.register(request("new-user", "existing@school.edu")));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(userRepository, never()).saveAndFlush(any());
        verify(userCredentialRepository, never()).save(any());
    }

    @Test
    void reservesConfiguredAdministratorUsername() {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> userRegistrationService.register(request("CONFIGURED-ADMIN", "new@school.edu")));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(userRepository, never()).saveAndFlush(any());
        verify(userCredentialRepository, never()).save(any());
    }

    private RegisterUserRequest request(String username, String email) {
        return new RegisterUserRequest(username, email, "New User", "a-long-password");
    }
}
