package com.classpilot.shared.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.classpilot.shared.tenant.TenantContext;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class OrganizationAuthorizationTest {

    private final JdbcTemplate jdbcTemplate = org.mockito.Mockito.mock(JdbcTemplate.class);
    private final OrganizationAuthorization authorization =
            new OrganizationAuthorization(jdbcTemplate);

    @AfterEach
    void clearContext() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void organizationAdminCanManageOnlyTheirSelectedOrganization() {
        authenticate("ROLE_USER", "ROLE_ADMIN");
        TenantContext.setCurrentTenantId("org-1");

        assertTrue(authorization.canAccess("org-1"));
        assertTrue(authorization.canManage("org-1"));
        assertFalse(authorization.canAccess("org-2"));
        assertFalse(authorization.canManage("org-2"));
    }

    @Test
    void classroomRolesCanReadTheirSelectedOrganizationButCannotManageIt() {
        authenticate("ROLE_USER", "ROLE_TEACHER");
        TenantContext.setCurrentTenantId("org-1");

        assertTrue(authorization.canAccess("org-1"));
        assertFalse(authorization.canManage("org-1"));
    }

    @Test
    void institutionAdminCannotManageInstitutionsOrOrganizationResources() {
        authenticate("ROLE_USER", "ROLE_INSTITUTION_ADMIN");
        TenantContext.setCurrentTenantId("org-1");

        assertTrue(authorization.canAccess("org-1"));
        assertFalse(authorization.canManage("org-1"));
        assertFalse(authorization.canManageInstitution("institution-1"));
        assertFalse(authorization.canManageInstitutionClasses("institution-1"));
    }

    @Test
    void institutionAdminCanManageClassesOnlyInTheirActiveInstitution() {
        authenticate("ROLE_USER", "ROLE_INSTITUTION_ADMIN");
        TenantContext.setCurrentTenantId("org-1");
        when(jdbcTemplate.queryForList(anyString(), eq(String.class), eq("alex.morgan"),
                eq("institution-1"), eq("org-1")))
                .thenReturn(List.of("org-1"));

        assertTrue(authorization.canManageInstitutionClasses("institution-1"));

        TenantContext.setCurrentTenantId("org-2");
        assertFalse(authorization.canManageInstitutionClasses("institution-1"));
    }

    @Test
    void institutionAdminCanManageTheirInstitutionBeforeSelectingOrganizationContext() {
        authenticate("ROLE_USER", "ROLE_INSTITUTION_ADMIN");
        when(jdbcTemplate.queryForList(anyString(), eq(String.class), eq("alex.morgan"), eq("institution-1")))
                .thenReturn(List.of("org-1"));

        assertTrue(authorization.canManageInstitutionClasses("institution-1"));
    }

    @Test
    void platformSuperAdminCanManageAcrossOrganizations() {
        authenticate("ROLE_SUPER_ADMIN", "ROLE_ADMIN", "ROLE_USER");

        assertTrue(authorization.canAccess("org-1"));
        assertTrue(authorization.canManage("org-1"));
        assertTrue(authorization.canManageInstitutionClasses("institution-1"));
    }

    private void authenticate(String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        "alex.morgan",
                        null,
                        java.util.Arrays.stream(authorities)
                                .map(SimpleGrantedAuthority::new)
                                .map(authority -> (org.springframework.security.core.GrantedAuthority) authority)
                                .toList()));
    }
}
