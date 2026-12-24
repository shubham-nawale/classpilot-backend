package com.classpilot.shared.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class SecurityAuthenticationManagerTest {

    @Test
    void configuredAdminCanAuthenticateRepeatedlyCaseInsensitively() {
        SecurityConfiguration configuration = new SecurityConfiguration();
        SecurityProperties properties = new SecurityProperties("PlatformAdmin", "admin-password");
        var passwordEncoder = new BCryptPasswordEncoder();
        RegisteredUserDetailsService registeredUsers = mock(RegisteredUserDetailsService.class);
        UserDetailsService userDetailsService =
                configuration.userDetailsService(properties, passwordEncoder, registeredUsers);
        var provider = configuration.authenticationProvider(userDetailsService, passwordEncoder);
        AuthenticationManager authenticationManager = configuration.authenticationManager(provider);

        var authenticated = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken("PLATFORMADMIN", "admin-password"));
        var authenticatedAgain = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken("platformadmin", "admin-password"));

        assertEquals("PlatformAdmin", authenticated.getName());
        assertEquals("PlatformAdmin", authenticatedAgain.getName());
        assertEquals("ROLE_ADMIN", authenticated.getAuthorities().iterator().next().getAuthority());
    }

    @Test
    void persistedUserAuthenticatesWithOnlyStandardUserAuthority() {
        SecurityConfiguration configuration = new SecurityConfiguration();
        SecurityProperties properties = new SecurityProperties("configured-admin", "admin-password");
        var passwordEncoder = new BCryptPasswordEncoder();
        RegisteredUserDetailsService registeredUsers = mock(RegisteredUserDetailsService.class);
        when(registeredUsers.loadUserByUsername("new-user"))
                .thenReturn(User.withUsername("new-user")
                        .password(passwordEncoder.encode("user-password"))
                        .authorities("ROLE_USER")
                        .build());
        UserDetailsService userDetailsService =
                configuration.userDetailsService(properties, passwordEncoder, registeredUsers);
        var provider = configuration.authenticationProvider(userDetailsService, passwordEncoder);
        AuthenticationManager authenticationManager = configuration.authenticationManager(provider);

        var authenticated = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken("new-user", "user-password"));

        assertEquals("new-user", authenticated.getName());
        assertEquals("ROLE_USER", authenticated.getAuthorities().iterator().next().getAuthority());
    }

    @Test
    void invalidPasswordIsRejectedByConfiguredAuthenticationManager() {
        SecurityConfiguration configuration = new SecurityConfiguration();
        SecurityProperties properties = new SecurityProperties("configured-admin", "admin-password");
        var passwordEncoder = new BCryptPasswordEncoder();
        RegisteredUserDetailsService registeredUsers = mock(RegisteredUserDetailsService.class);
        UserDetailsService userDetailsService =
                configuration.userDetailsService(properties, passwordEncoder, registeredUsers);
        var provider = configuration.authenticationProvider(userDetailsService, passwordEncoder);
        AuthenticationManager authenticationManager = configuration.authenticationManager(provider);

        assertThrows(
                BadCredentialsException.class,
                () -> authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken("configured-admin", "wrong-password")));
    }
}
