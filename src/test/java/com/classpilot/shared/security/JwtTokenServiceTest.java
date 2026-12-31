package com.classpilot.shared.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

class JwtTokenServiceTest {

    private static final String SECRET = "a-test-secret-long-enough-for-hmac-sha-256";
    private JwtTokenService service;

    @BeforeEach
    void setUp() {
        service = new JwtTokenService(new JwtProperties(SECRET, 60_000L, "classpilot-tests"));
        service.init();
    }

    @Test
    void tokenContainsUserIdentityAllMembershipsAndOnlyTheSelectedOrganizationAuthorities() {
        UserAuthorizationContext.OrganizationAuthorizationContext north =
                new UserAuthorizationContext.OrganizationAuthorizationContext(
                        "org-north",
                        "North Academy",
                        List.of("ROLE_ADMIN", "ROLE_TEACHER"),
                        List.of(new UserAuthorizationContext.InstitutionAuthorizationContext(
                                "inst-north",
                                "North Campus",
                                "SCHOOL",
                                List.of("ROLE_TEACHER"))));
        UserAuthorizationContext.OrganizationAuthorizationContext south =
                new UserAuthorizationContext.OrganizationAuthorizationContext(
                        "org-south",
                        "South Academy",
                        List.of("ROLE_STUDENT"),
                        List.of());
        UserAuthorizationContext context = new UserAuthorizationContext(
                "user-id",
                "alex.morgan",
                "Alex Morgan",
                List.of(),
                List.of(north, south));
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                "alex.morgan",
                null,
                List.of());

        String token = service.generateToken(authentication, context, "org-south");
        Claims claims = parse(token);

        assertEquals("alex.morgan", claims.getSubject());
        assertEquals("user-id", claims.get("userId", String.class));
        assertEquals("org-south", claims.get("orgId", String.class));
        assertEquals("org-south", claims.get("activeOrganizationId", String.class));
        assertEquals(List.of("ROLE_USER", "ROLE_STUDENT"), claims.get("roles", List.class));
        assertEquals(2, claims.get("organizations", List.class).size());
        var northOrganization = (java.util.Map<?, ?>) claims.get("organizations", List.class).get(0);
        var northInstitution = (java.util.Map<?, ?>)
                ((List<?>) northOrganization.get("institutions")).get(0);
        assertEquals("SCHOOL", northInstitution.get("institutionType"));
        assertEquals(List.of("ROLE_STUDENT"), claims.get("organizationRoles", List.class));
        assertEquals("ROLE_STUDENT", claims.get("role", String.class));
        assertTrue(service.validateToken(token));
    }

    @Test
    void unscopedTokenDoesNotGrantMembershipRolesBeforeOrganizationSelection() {
        UserAuthorizationContext context = new UserAuthorizationContext(
                "user-id",
                "alex.morgan",
                "Alex Morgan",
                List.of(),
                List.of(new UserAuthorizationContext.OrganizationAuthorizationContext(
                        "org-1", "North Academy", List.of("ROLE_ADMIN"), List.of())));
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                "alex.morgan",
                null,
                List.of());

        Claims claims = parse(service.generateToken(authentication, context, null));

        assertEquals(List.of("ROLE_USER"), claims.get("roles", List.class));
        assertEquals(null, claims.get("orgId"));
        assertEquals(List.of("ROLE_ADMIN"), ((java.util.Map<?, ?>) claims.get("organizations", List.class).get(0))
                .get("roles"));
    }

    private Claims parse(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .requireIssuer("classpilot-tests")
                .build()
                .parseClaimsJws(token)
                .getBody();
    }
}
