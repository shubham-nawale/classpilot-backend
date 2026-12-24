package com.classpilot.shared.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.classpilot.shared.identity.domain.enums.UserStatus;
import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.domain.model.UserCredential;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserCredentialRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@ExtendWith(MockitoExtension.class)
class RegisteredUserDetailsServiceTest {

    @Mock
    private UserCredentialRepository userCredentialRepository;

    @Test
    void loadsRegisteredUserWithOnlyStandardUserAuthority() {
        User registeredUser = new User("new-user", "new@school.edu", "New User");
        UserCredential credential = new UserCredential(registeredUser, "encoded-password");
        when(userCredentialRepository.findByUser_Username("new-user"))
                .thenReturn(Optional.of(credential));
        RegisteredUserDetailsService service = new RegisteredUserDetailsService(userCredentialRepository);

        var userDetails = service.loadUserByUsername("NEW-USER");

        assertEquals("new-user", userDetails.getUsername());
        assertEquals("encoded-password", userDetails.getPassword());
        assertEquals(java.util.Set.of(new SimpleGrantedAuthority("ROLE_USER")), userDetails.getAuthorities());
        assertTrue(userDetails.isEnabled());
    }

    @Test
    void disabledRegisteredUserCannotAuthenticate() {
        User registeredUser = new User("disabled-user", "disabled@school.edu", "Disabled User");
        registeredUser.changeStatus(UserStatus.DISABLED);
        UserCredential credential = new UserCredential(registeredUser, "encoded-password");
        when(userCredentialRepository.findByUser_Username("disabled-user"))
                .thenReturn(Optional.of(credential));
        RegisteredUserDetailsService service = new RegisteredUserDetailsService(userCredentialRepository);

        assertFalse(service.loadUserByUsername("disabled-user").isEnabled());
    }
}
