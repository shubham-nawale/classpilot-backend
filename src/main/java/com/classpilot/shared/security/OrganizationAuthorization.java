package com.classpilot.shared.security;

import com.classpilot.shared.tenant.TenantContext;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component("organizationAuthorization")
public class OrganizationAuthorization {

    private final JdbcTemplate jdbcTemplate;

    public OrganizationAuthorization(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean canAccess(String organizationId) {
        Authentication authentication = currentAuthentication();
        return hasAuthority(authentication, "ROLE_SUPER_ADMIN")
                || isActiveOrganization(authentication, organizationId);
    }

    public boolean canManage(String organizationId) {
        Authentication authentication = currentAuthentication();
        return hasAuthority(authentication, "ROLE_SUPER_ADMIN")
                || (hasAuthority(authentication, "ROLE_ADMIN")
                        && isActiveOrganization(authentication, organizationId));
    }

    public boolean canAccessInstitution(String institutionId) {
        return organizationIdForInstitution(institutionId)
                .map(this::canAccess)
                .orElse(false);
    }

    public boolean canManageInstitution(String institutionId) {
        return organizationIdForInstitution(institutionId)
                .map(this::canManage)
                .orElse(false);
    }

    private java.util.Optional<String> organizationIdForInstitution(String institutionId) {
        List<String> organizationIds = jdbcTemplate.queryForList(
                "SELECT organization_id FROM institutions WHERE id = ?",
                String.class,
                institutionId);
        return organizationIds.stream().findFirst();
    }

    private boolean isActiveOrganization(Authentication authentication, String organizationId) {
        return authentication != null
                && authentication.isAuthenticated()
                && organizationId != null
                && organizationId.equals(TenantContext.getCurrentTenantId())
                && hasAuthority(authentication, "ROLE_USER");
    }

    private Authentication currentAuthentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }

    private boolean hasAuthority(Authentication authentication, String authority) {
        return authentication != null
                && authentication.isAuthenticated()
                && authentication.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .anyMatch(authority::equals);
    }
}
