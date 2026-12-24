package com.classpilot.shared.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.classpilot.shared.identity.domain.model.FirebaseIdentity;
import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.infrastructure.persistence.repository.FirebaseIdentityRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.server.ResponseStatusException;

class FirebaseAuthenticationServiceTest {

    private final FirebaseTokenVerifier tokenVerifier = org.mockito.Mockito.mock(FirebaseTokenVerifier.class);
    private final FirebaseIdentityRepository identityRepository =
            org.mockito.Mockito.mock(FirebaseIdentityRepository.class);
    private final UserRepository userRepository = org.mockito.Mockito.mock(UserRepository.class);
    private final JwtTokenService jwtTokenService = org.mockito.Mockito.mock(JwtTokenService.class);
    private final AuthorizationContextService authorizationContextService =
            org.mockito.Mockito.mock(AuthorizationContextService.class);
    private FirebaseAuthenticationService service;

    @BeforeEach
    void setUp() {
        service = new FirebaseAuthenticationService(
                tokenVerifier,
                identityRepository,
                userRepository,
                jwtTokenService,
                authorizationContextService);
    }

    @Test
    void createsStandardAccountForVerifiedGoogleIdentity() {
        FirebaseIdentityClaims claims = new FirebaseIdentityClaims(
                "firebase-uid",
                "google.com",
                "alex@school.edu",
                true,
                "Alex Morgan");
        when(tokenVerifier.verify("id-token")).thenReturn(claims);
        when(identityRepository.findById(claims.uid())).thenReturn(Optional.empty());
        when(userRepository.existsByEmail("alex@school.edu")).thenReturn(false);
        when(userRepository.existsByUsername(any())).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(identityRepository.saveAndFlush(any(FirebaseIdentity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(authorizationContextService.load(any())).thenReturn(
                new UserAuthorizationContext(
                        "user-id", "firebase-user", "Alex Morgan", List.of(), List.of()));
        when(jwtTokenService.generateToken(any(), any(), any())).thenReturn("signed-jwt");

        var result = service.authenticate("id-token");

        assertEquals("signed-jwt", result.get("token"));
        assertEquals("Alex Morgan", result.get("displayName"));
        ArgumentCaptor<FirebaseIdentity> identityCaptor = ArgumentCaptor.forClass(FirebaseIdentity.class);
        verify(identityRepository).saveAndFlush(identityCaptor.capture());
        assertEquals("google.com", identityCaptor.getValue().getProviderId());
        assertEquals("alex@school.edu", identityCaptor.getValue().getUser().getEmail());

        ArgumentCaptor<org.springframework.security.core.Authentication> authenticationCaptor =
                ArgumentCaptor.forClass(org.springframework.security.core.Authentication.class);
        verify(jwtTokenService).generateToken(authenticationCaptor.capture(), any(), any());
        UsernamePasswordAuthenticationToken authentication =
                (UsernamePasswordAuthenticationToken) authenticationCaptor.getValue();
        assertEquals(true, authentication.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_USER")));
    }

    @Test
    void reusesExistingFirebaseAccountWithoutCreatingAnotherUser() {
        User user = new User("firebase-user", null, "ClassPilot Learner");
        FirebaseIdentity identity = new FirebaseIdentity("uid", user, "phone");
        when(tokenVerifier.verify("id-token"))
                .thenReturn(new FirebaseIdentityClaims("uid", "phone", null, false, null));
        when(identityRepository.findById("uid")).thenReturn(Optional.of(identity));
        when(authorizationContextService.load(any())).thenReturn(
                new UserAuthorizationContext(user.getId(), user.getUsername(), user.getDisplayName(), List.of(), List.of()));
        when(jwtTokenService.generateToken(any(), any(), any())).thenReturn("signed-jwt");

        var result = service.authenticate("id-token");

        assertEquals("firebase-user", result.get("username"));
        verify(userRepository, never()).saveAndFlush(any());
        verify(identityRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsProvidersOtherThanGoogleAndPhone() {
        when(tokenVerifier.verify("id-token"))
                .thenReturn(new FirebaseIdentityClaims("uid", "password", null, false, null));

        assertThrows(BadCredentialsException.class, () -> service.authenticate("id-token"));
        verify(identityRepository, never()).findById(any());
    }

    @Test
    void preventsAutomaticLinkingToAnExistingPasswordAccount() {
        when(tokenVerifier.verify("id-token"))
                .thenReturn(new FirebaseIdentityClaims("uid", "google.com", "alex@school.edu", true, "Alex"));
        when(identityRepository.findById("uid")).thenReturn(Optional.empty());
        when(userRepository.existsByEmail("alex@school.edu")).thenReturn(true);

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class, () -> service.authenticate("id-token"));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsDisabledFirebaseAccounts() {
        User user = new User("firebase-user", null, "ClassPilot Learner");
        user.changeStatus(com.classpilot.shared.identity.domain.enums.UserStatus.DISABLED);
        when(tokenVerifier.verify("id-token"))
                .thenReturn(new FirebaseIdentityClaims("uid", "phone", null, false, null));
        when(identityRepository.findById("uid"))
                .thenReturn(Optional.of(new FirebaseIdentity("uid", user, "phone")));

        assertThrows(DisabledException.class, () -> service.authenticate("id-token"));
        verify(jwtTokenService, never()).generateToken(any(), any(), any());
    }
}
