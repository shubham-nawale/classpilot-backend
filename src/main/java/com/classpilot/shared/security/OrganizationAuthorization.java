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

    public boolean canManageInstitutionClasses(String institutionId) {
        Authentication authentication = currentAuthentication();
        if (hasAuthority(authentication, "ROLE_SUPER_ADMIN") || canManageInstitution(institutionId)) {
            return true;
        }
        if (!hasAuthority(authentication, "ROLE_INSTITUTION_ADMIN")) {
            return false;
        }
        // Direct active membership is the scope when no organization context has been selected yet.
        if (TenantContext.DEFAULT_TENANT_ID.equals(TenantContext.getCurrentTenantId())) {
            return jdbcTemplate.queryForList("""
                    SELECT i.organization_id
                    FROM institution_memberships im
                    JOIN users u ON u.id = im.user_id
                    JOIN institutions i ON i.id = im.institution_id
                    JOIN organizations o ON o.id = i.organization_id
                    WHERE u.username = ?
                      AND im.institution_id = ?
                      AND im.role IN ('INSTITUTION_ADMIN', 'ADMIN')
                      AND im.status = 'ACTIVE'
                      AND i.status = 'ACTIVE'
                      AND o.status = 'ACTIVE'
                    """, String.class, authentication.getName(), institutionId)
                    .size() > 0;
        }
        return jdbcTemplate.queryForList("""
                SELECT i.organization_id
                FROM institution_memberships im
                JOIN users u ON u.id = im.user_id
                JOIN institutions i ON i.id = im.institution_id
                WHERE u.username = ?
                  AND im.institution_id = ?
                  AND im.role IN ('INSTITUTION_ADMIN', 'ADMIN')
                  AND im.status = 'ACTIVE'
                  AND i.status = 'ACTIVE'
                  AND i.organization_id = ?
                """, String.class, authentication.getName(), institutionId, TenantContext.getCurrentTenantId())
                .size() > 0;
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
