package com.classpilot.shared.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

class AuthorizationContextServiceTest {

    private final UserRepository userRepository = org.mockito.Mockito.mock(UserRepository.class);
    private final JdbcTemplate jdbcTemplate = org.mockito.Mockito.mock(JdbcTemplate.class);
    private AuthorizationContextService service;

    @BeforeEach
    void setUp() {
        service = new AuthorizationContextService(userRepository, jdbcTemplate);
    }

    @Test
    void loadsPlatformAndMultipleOrganizationRolesIntoDistinctOrganizationScopes() {
        User user = new User("alex.morgan", "alex@school.edu", "Alex Morgan");
        when(userRepository.findByUsername("alex.morgan")).thenReturn(Optional.of(user));
        when(jdbcTemplate.queryForList(anyString(), eq(String.class), any(Object[].class)))
                .thenReturn(List.of("PLATFORM_ADMIN"));
        when(jdbcTemplate.queryForList(contains("FROM organization_memberships"), any(Object[].class)))
                .thenReturn(List.of(Map.of(
                        "organization_id", "org-1",
                        "organization_name", "North Academy",
                        "role", "ORGANIZATION_ADMIN")));
        when(jdbcTemplate.queryForList(contains("FROM institution_memberships"), any(Object[].class)))
                .thenReturn(List.of(
                        Map.of(
                                "organization_id", "org-1",
                                "organization_name", "North Academy",
                                "institution_id", "inst-1",
                                "institution_name", "North Campus",
                                "institution_type", "SCHOOL",
                                "role", "TEACHER"),
                        Map.of(
                                "organization_id", "org-2",
                                "organization_name", "South Academy",
                                "institution_id", "inst-2",
                                "institution_name", "South Campus",
                                "institution_type", "COACHING",
                                "role", "STUDENT")));

        UserAuthorizationContext context = service.load(
                UsernamePasswordAuthenticationToken.authenticated("alex.morgan", null, List.of()));

        assertEquals(user.getId(), context.userId());
        assertEquals(List.of("ROLE_SUPER_ADMIN", "ROLE_ADMIN"), context.platformRoles());
        assertEquals(2, context.organizations().size());
        assertEquals("North Academy", context.organizations().get(0).name());
        assertEquals(List.of("ROLE_ADMIN", "ROLE_TEACHER"), context.organizations().get(0).roles());
        assertEquals("North Campus", context.organizations().get(0).institutions().get(0).name());
        assertEquals("SCHOOL", context.organizations().get(0).institutions().get(0).institutionType());
        assertEquals(List.of("ROLE_STUDENT"), context.organizations().get(1).roles());
        assertEquals("South Campus", context.organizations().get(1).institutions().get(0).name());
    }

    @Test
    void userCannotSelectOrganizationOutsideMemberships() {
        User user = new User("alex.morgan", "alex@school.edu", "Alex Morgan");
        when(userRepository.findByUsername("alex.morgan")).thenReturn(Optional.of(user));
        when(jdbcTemplate.queryForList(anyString(), eq(String.class), any(Object[].class))).thenReturn(List.of());
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());
        UserAuthorizationContext context = service.load(
                UsernamePasswordAuthenticationToken.authenticated("alex.morgan", null, List.of()));

        assertThrows(AccessDeniedException.class, () -> service.selectOrganization(context, "other-org"));
    }

    @Test
    void institutionAdminMembershipDoesNotBecomeOrganizationAdminAuthority() {
        User user = new User("alex.morgan", "alex@school.edu", "Alex Morgan");
        when(userRepository.findByUsername("alex.morgan")).thenReturn(Optional.of(user));
        when(jdbcTemplate.queryForList(anyString(), eq(String.class), any(Object[].class))).thenReturn(List.of());
        when(jdbcTemplate.queryForList(contains("FROM organization_memberships"), any(Object[].class)))
                .thenReturn(List.of());
        when(jdbcTemplate.queryForList(contains("FROM institution_memberships"), any(Object[].class)))
                .thenReturn(List.of(Map.of(
                        "organization_id", "org-1",
                        "organization_name", "North Academy",
                        "institution_id", "inst-1",
                        "institution_name", "North Campus",
                        "institution_type", "COACHING",
                        "role", "INSTITUTION_ADMIN")));

        UserAuthorizationContext context = service.load(
                UsernamePasswordAuthenticationToken.authenticated("alex.morgan", null, List.of()));

        assertEquals(List.of("ROLE_INSTITUTION_ADMIN"), context.organizations().get(0).roles());
        assertEquals(List.of("ROLE_INSTITUTION_ADMIN"),
                context.organizations().get(0).institutions().get(0).roles());
        assertEquals("COACHING", context.organizations().get(0).institutions().get(0).institutionType());
    }
}
