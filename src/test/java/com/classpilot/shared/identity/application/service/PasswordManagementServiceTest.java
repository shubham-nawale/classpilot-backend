package com.classpilot.shared.identity.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.domain.model.UserCredential;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserCredentialRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class PasswordManagementServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private UserCredentialRepository userCredentialRepository;
    @Mock private PasswordEncoder passwordEncoder;

    @Test
    void changingTemporaryPasswordStoresHashAndClearsRequiredFlag() {
        User student = new User("student.one", null, "Student One");
        student.requirePasswordChange();
        UserCredential credential = new UserCredential(student, "old-hash");
        PasswordManagementService service = new PasswordManagementService(
                userRepository, userCredentialRepository, passwordEncoder);
        when(userRepository.findByUsername("student.one")).thenReturn(Optional.of(student));
        when(userCredentialRepository.findByUser_Id(student.getId())).thenReturn(Optional.of(credential));
        when(passwordEncoder.encode("new-secret-password")).thenReturn("new-password-hash");

        service.changeTemporaryPassword("student.one", "new-secret-password");

        assertEquals("new-password-hash", credential.getPasswordHash());
        assertFalse(student.mustChangePassword());
        verify(userCredentialRepository).save(credential);
        verify(userRepository).save(student);
    }

    @Test
    void rejectsPasswordOutsideBcryptUtf8LimitWithoutUpdatingCredentials() {
        User student = new User("student.one", null, "Student One");
        student.requirePasswordChange();
        PasswordManagementService service = new PasswordManagementService(
                userRepository, userCredentialRepository, passwordEncoder);
        when(userRepository.findByUsername("student.one")).thenReturn(Optional.of(student));

        assertThrows(ResponseStatusException.class, () -> service.changeTemporaryPassword(
                "student.one", "é".repeat(37)));
        verify(userCredentialRepository, never()).findByUser_Id(any());
        verify(passwordEncoder, never()).encode(any(CharSequence.class));
    }

    @Test
    void rejectsChangesWhenUserDoesNotHaveTemporaryPasswordFlag() {
        User user = new User("student.one", null, "Student One");
        PasswordManagementService service = new PasswordManagementService(
                userRepository, userCredentialRepository, passwordEncoder);
        when(userRepository.findByUsername("student.one")).thenReturn(Optional.of(user));

        assertThrows(AccessDeniedException.class, () -> service.changeTemporaryPassword(
                "student.one", "new-secret-password"));
        verify(userCredentialRepository, never()).findByUser_Id(any());
        verify(userRepository, never()).save(any());
    }
}
