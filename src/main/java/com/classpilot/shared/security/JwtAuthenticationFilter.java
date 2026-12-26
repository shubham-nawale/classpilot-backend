package com.classpilot.shared.security;

import com.classpilot.shared.tenant.TenantContext;
import com.classpilot.shared.tenant.TenantContextFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenService jwtTokenService;
    private final AuthorizationContextService authorizationContextService;

    public JwtAuthenticationFilter(
            JwtTokenService jwtTokenService,
            AuthorizationContextService authorizationContextService) {
        this.jwtTokenService = jwtTokenService;
        this.authorizationContextService = authorizationContextService;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        try {
            String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (authorization != null && authorization.startsWith("Bearer ")) {
                String token = authorization.substring(7).trim();
                if (jwtTokenService.validateToken(token)) {
                    String username = jwtTokenService.extractUsername(token);
                    request.setAttribute(TenantContextFilter.JWT_AUTHENTICATED_ATTRIBUTE, Boolean.TRUE);
                    Authentication tokenAuthentication = new UsernamePasswordAuthenticationToken(
                            username,
                            null,
                            jwtTokenService.extractAuthorities(token).stream()
                                    .map(SimpleGrantedAuthority::new)
                                    .toList());
                    try {
                        UserAuthorizationContext authorizationContext =
                                authorizationContextService.load(tokenAuthentication);
                        Set<String> currentRoles = new LinkedHashSet<>(authorizationContext.platformRoles());
                        currentRoles.add("ROLE_USER");

                        String organizationId = jwtTokenService.extractOrgId(token);
                        if (organizationId != null && !organizationId.isBlank()) {
                            var organizationAccess = authorizationContext.organizations().stream()
                                    .filter(organization ->
                                            organization.organizationId().equals(organizationId))
                                    .findFirst();
                            if (organizationAccess.isPresent()) {
                                currentRoles.addAll(organizationAccess.get().roles());
                                setTenant(request, organizationId);
                            } else if (currentRoles.contains("ROLE_SUPER_ADMIN")) {
                                var selectedOrganization = authorizationContextService.selectOrganization(
                                        authorizationContext, organizationId);
                                currentRoles.addAll(selectedOrganization.roles());
                                setTenant(request, organizationId);
                            } else {
                                clearTenant(request);
                            }
                        } else {
                            clearTenant(request);
                        }

                        if (authorizationContext.mustChangePassword()) {
                            currentRoles.clear();
                            currentRoles.add("ROLE_PASSWORD_CHANGE_REQUIRED");
                            clearTenant(request);
                        }

                        List<SimpleGrantedAuthority> authorities = currentRoles.stream()
                                .map(SimpleGrantedAuthority::new)
                                .toList();
                        Authentication authentication =
                                new UsernamePasswordAuthenticationToken(username, null, authorities);
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    } catch (UsernameNotFoundException exception) {
                        Authentication authentication = new UsernamePasswordAuthenticationToken(
                                username,
                                null,
                                List.of(new SimpleGrantedAuthority("ROLE_USER")));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                        clearTenant(request);
                    }
                }
            }

            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    private void setTenant(HttpServletRequest request, String organizationId) {
        request.setAttribute(TenantContextFilter.JWT_TENANT_ATTRIBUTE, organizationId);
        TenantContext.setCurrentTenantId(organizationId);
    }

    private void clearTenant(HttpServletRequest request) {
        request.removeAttribute(TenantContextFilter.JWT_TENANT_ATTRIBUTE);
        TenantContext.clear();
    }
}
