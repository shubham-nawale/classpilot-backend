package com.classpilot.shared.security;

import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthorizationContextService {

    private static final String PLATFORM_ROLES_SQL = """
            SELECT pr.code
            FROM user_platform_roles upr
            JOIN platform_roles pr ON pr.id = upr.platform_role_id
            WHERE upr.user_id = ?
            """;

    private static final String ORGANIZATION_MEMBERSHIPS_SQL = """
            SELECT o.id AS organization_id, o.name AS organization_name, om.role AS role
            FROM organization_memberships om
            JOIN organizations o ON o.id = om.organization_id
            WHERE om.user_id = ? AND om.status = 'ACTIVE' AND o.status = 'ACTIVE'
            ORDER BY o.name
            """;

    private static final String INSTITUTION_MEMBERSHIPS_SQL = """
            SELECT i.id AS institution_id, i.organization_id AS organization_id,
                   o.name AS organization_name, i.name AS institution_name,
                   i.institution_type AS institution_type, im.role AS role
            FROM institution_memberships im
            JOIN institutions i ON i.id = im.institution_id
            JOIN organizations o ON o.id = i.organization_id
            WHERE im.user_id = ? AND im.status = 'ACTIVE'
                  AND i.status = 'ACTIVE' AND o.status = 'ACTIVE'
            ORDER BY i.name
            """;

    private final UserRepository userRepository;
    private final JdbcTemplate jdbcTemplate;

    public AuthorizationContextService(UserRepository userRepository, JdbcTemplate jdbcTemplate) {
        this.userRepository = userRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public UserAuthorizationContext load(Authentication authentication) {
        String username = authentication.getName();
        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null) {
            List<String> authorities = authentication.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .toList();
            if (authorities.contains("ROLE_SUPER_ADMIN")) {
                return new UserAuthorizationContext(
                        "system:" + username,
                        username,
                        username,
                        List.of("ROLE_SUPER_ADMIN", "ROLE_ADMIN"),
                        List.of());
            }
            throw new UsernameNotFoundException("Authenticated user no longer exists");
        }

        List<String> platformRoles = jdbcTemplate.queryForList(
                        PLATFORM_ROLES_SQL,
                        String.class,
                        user.getId())
                .stream()
                .map(AuthorizationContextService::mapPlatformRole)
                .flatMap(List::stream)
                .distinct()
                .toList();

        Map<String, OrganizationBuilder> organizations = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(ORGANIZATION_MEMBERSHIPS_SQL, user.getId())) {
            String organizationId = value(row, "organization_id");
            OrganizationBuilder organization = organizations.computeIfAbsent(
                    organizationId,
                    id -> new OrganizationBuilder(id, value(row, "organization_name")));
            organization.roles.addAll(mapMembershipRole(value(row, "role")));
        }

        for (Map<String, Object> row : jdbcTemplate.queryForList(INSTITUTION_MEMBERSHIPS_SQL, user.getId())) {
            String organizationId = value(row, "organization_id");
            OrganizationBuilder organization = organizations.get(organizationId);
            if (organization == null) {
                organization = new OrganizationBuilder(organizationId, value(row, "organization_name"));
                organizations.put(organizationId, organization);
            }

            String institutionId = value(row, "institution_id");
            InstitutionBuilder institution = organization.institutions.computeIfAbsent(
                    institutionId,
                    id -> new InstitutionBuilder(
                            id, value(row, "institution_name"), value(row, "institution_type")));
            List<String> roles = mapInstitutionMembershipRole(value(row, "role"));
            institution.roles.addAll(roles);
            organization.roles.addAll(roles);
        }

        List<UserAuthorizationContext.OrganizationAuthorizationContext> organizationAccess =
                organizations.values().stream()
                        .map(OrganizationBuilder::build)
                        .toList();
        return new UserAuthorizationContext(
                user.getId(),
                user.getUsername(),
                user.getDisplayName(),
                platformRoles,
                organizationAccess,
                user.mustChangePassword());
    }

    @Transactional(readOnly = true)
    public UserAuthorizationContext.OrganizationAuthorizationContext selectOrganization(
            UserAuthorizationContext context,
            String organizationId) {
        var membership = context.organizations().stream()
                .filter(organization -> organization.organizationId().equals(organizationId))
                .findFirst();
        if (membership.isPresent()) {
            return membership.get();
        }
        if (!context.platformRoles().contains("ROLE_SUPER_ADMIN")) {
            throw new AccessDeniedException("You do not have access to this organization");
        }

        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT id AS organization_id, name AS organization_name
                FROM organizations
                WHERE id = ? AND status = 'ACTIVE'
                """, organizationId);
        if (rows.isEmpty()) {
            throw new AccessDeniedException("You do not have access to this organization");
        }
        return new UserAuthorizationContext.OrganizationAuthorizationContext(
                value(rows.get(0), "organization_id"),
                value(rows.get(0), "organization_name"),
                List.of("ROLE_ADMIN"),
                List.of());
    }

    private static List<String> mapPlatformRole(String role) {
        return switch (role.toUpperCase(Locale.ROOT)) {
            case "PLATFORM_ADMIN", "SUPER_ADMIN" -> List.of("ROLE_SUPER_ADMIN", "ROLE_ADMIN");
            default -> List.of("ROLE_" + role.toUpperCase(Locale.ROOT));
        };
    }

    private static List<String> mapMembershipRole(String role) {
        return switch (role.toUpperCase(Locale.ROOT)) {
            case "ORGANIZATION_OWNER", "ORGANIZATION_ADMIN", "ADMIN" ->
                List.of("ROLE_ADMIN");
            case "TEACHER" -> List.of("ROLE_TEACHER");
            case "STUDENT" -> List.of("ROLE_STUDENT");
            case "PARENT" -> List.of("ROLE_PARENT");
            case "ACCOUNTANT" -> List.of("ROLE_ACCOUNTANT");
            default -> List.of("ROLE_USER");
        };
    }

    private static List<String> mapInstitutionMembershipRole(String role) {
        return switch (role.toUpperCase(Locale.ROOT)) {
            case "INSTITUTION_ADMIN", "ADMIN" -> List.of("ROLE_INSTITUTION_ADMIN");
            default -> mapMembershipRole(role);
        };
    }

    private static String value(Map<String, Object> row, String key) {
        Object value = row.get(key);
        if (value == null) {
            value = row.get(key.toUpperCase(Locale.ROOT));
        }
        return value == null ? "" : value.toString();
    }

    private static final class OrganizationBuilder {
        private final String id;
        private final String name;
        private final Set<String> roles = new LinkedHashSet<>();
        private final Map<String, InstitutionBuilder> institutions = new LinkedHashMap<>();

        private OrganizationBuilder(String id, String name) {
            this.id = id;
            this.name = name;
        }

        private UserAuthorizationContext.OrganizationAuthorizationContext build() {
            return new UserAuthorizationContext.OrganizationAuthorizationContext(
                    id,
                    name,
                    List.copyOf(roles),
                    institutions.values().stream().map(InstitutionBuilder::build).toList());
        }
    }

    private static final class InstitutionBuilder {
        private final String id;
        private final String name;
        private final String institutionType;
        private final Set<String> roles = new LinkedHashSet<>();

        private InstitutionBuilder(String id, String name, String institutionType) {
            this.id = id;
            this.name = name;
            this.institutionType = institutionType;
        }

        private UserAuthorizationContext.InstitutionAuthorizationContext build() {
            return new UserAuthorizationContext.InstitutionAuthorizationContext(
                    id,
                    name,
                    institutionType,
                    List.copyOf(roles));
        }
    }
}
