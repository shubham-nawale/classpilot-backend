package com.classpilot.shared.tenant;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class TenantContextFilter extends OncePerRequestFilter {

    public static final String HEADER_NAME = "X-Tenant-Id";
    public static final String JWT_AUTHENTICATED_ATTRIBUTE = TenantContextFilter.class.getName() + ".jwtAuthenticated";
    public static final String JWT_TENANT_ATTRIBUTE = TenantContextFilter.class.getName() + ".jwtTenant";

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        boolean authenticatedByJwt = Boolean.TRUE.equals(request.getAttribute(JWT_AUTHENTICATED_ATTRIBUTE));
        String tenantId = authenticatedByJwt
                ? Optional.ofNullable((String) request.getAttribute(JWT_TENANT_ATTRIBUTE))
                        .map(String::trim)
                        .filter(value -> !value.isBlank())
                        .orElse(TenantContext.DEFAULT_TENANT_ID)
                : Optional.ofNullable(request.getHeader(HEADER_NAME))
                        .map(String::trim)
                        .filter(value -> !value.isBlank())
                        .orElse(TenantContext.DEFAULT_TENANT_ID);

        TenantContext.setCurrentTenantId(tenantId);
        response.setHeader(HEADER_NAME, tenantId);

        try {
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }
}
