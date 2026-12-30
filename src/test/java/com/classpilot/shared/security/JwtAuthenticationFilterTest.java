package com.classpilot.shared.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.classpilot.shared.tenant.TenantContextFilter;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    @Mock private JwtTokenService jwtTokenService;
    @Mock private AuthorizationContextService authorizationContextService;

    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        filter = new JwtAuthenticationFilter(jwtTokenService, authorizationContextService);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void removedMembershipDoesNotRetainRolesFromAnExistingToken() throws Exception {
        MockHttpServletRequest request = authenticatedRequest();
        when(jwtTokenService.extractOrgId("valid-token")).thenReturn("org-1");
        when(authorizationContextService.load(org.mockito.ArgumentMatchers.any(Authentication.class)))
                .thenReturn(new UserAuthorizationContext("user-1", "member", "Member", List.of(), List.of()));

        filter.doFilter(
                request,
                new MockHttpServletResponse(),
                new MockFilterChain());

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_USER")));
        assertFalse(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN")));
        assertNull(request.getAttribute(TenantContextFilter.JWT_TENANT_ATTRIBUTE));
    }

    @Test
    void currentMembershipRolesReplaceStaleTokenRoles() throws Exception {
        MockHttpServletRequest request = authenticatedRequest();
        when(jwtTokenService.extractOrgId("valid-token")).thenReturn("org-1");
        UserAuthorizationContext.OrganizationAuthorizationContext organization =
                new UserAuthorizationContext.OrganizationAuthorizationContext(
                        "org-1", "North Academy", List.of("ROLE_TEACHER"), List.of());
        when(authorizationContextService.load(org.mockito.ArgumentMatchers.any(Authentication.class)))
                .thenReturn(new UserAuthorizationContext(
                        "user-1", "member", "Member", List.of(), List.of(organization)));

        filter.doFilter(
                request,
                new MockHttpServletResponse(),
                new MockFilterChain());

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_TEACHER")));
        assertFalse(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN")));
        assertEquals("org-1", request.getAttribute(TenantContextFilter.JWT_TENANT_ATTRIBUTE));
    }

    @Test
    void missingUserRecordKeepsOnlyBaseUserAccess() throws Exception {
        MockHttpServletRequest request = authenticatedRequest();
        when(authorizationContextService.load(org.mockito.ArgumentMatchers.any(Authentication.class)))
                .thenThrow(new UsernameNotFoundException("User no longer exists"));

        filter.doFilter(
                request,
                new MockHttpServletResponse(),
                new MockFilterChain());

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_USER")));
        assertFalse(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN")));
        assertNull(request.getAttribute(TenantContextFilter.JWT_TENANT_ATTRIBUTE));
    }

    @Test
    void temporaryPasswordTokenHasOnlyPasswordChangeAuthorityAndNoTenant() throws Exception {
        MockHttpServletRequest request = authenticatedRequest();
        UserAuthorizationContext.OrganizationAuthorizationContext organization =
                new UserAuthorizationContext.OrganizationAuthorizationContext(
                        "org-1", "North Academy", List.of("ROLE_STUDENT"), List.of());
        when(jwtTokenService.extractOrgId("valid-token")).thenReturn("org-1");
        when(authorizationContextService.load(org.mockito.ArgumentMatchers.any(Authentication.class)))
                .thenReturn(new UserAuthorizationContext(
                        "user-1", "member", "Member", List.of(), List.of(organization), true));

        filter.doFilter(
                request,
                new MockHttpServletResponse(),
                new MockFilterChain());

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertEquals(List.of("ROLE_PASSWORD_CHANGE_REQUIRED"), authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .toList());
        assertNull(request.getAttribute(TenantContextFilter.JWT_TENANT_ATTRIBUTE));
    }

    private MockHttpServletRequest authenticatedRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer valid-token");
        when(jwtTokenService.validateToken("valid-token")).thenReturn(true);
        when(jwtTokenService.extractUsername("valid-token")).thenReturn("member");
        when(jwtTokenService.extractAuthorities("valid-token")).thenReturn(List.of("ROLE_ADMIN", "ROLE_USER"));
        return request;
    }
}
