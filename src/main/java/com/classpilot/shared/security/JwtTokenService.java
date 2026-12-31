package com.classpilot.shared.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;

@Service
public class JwtTokenService {

    private final JwtProperties jwtProperties;
    private Key signingKey;

    public JwtTokenService(JwtProperties jwtProperties) {
        this.jwtProperties = jwtProperties;
    }

    @PostConstruct
    public void init() {
        byte[] keyBytes = Decoders.BASE64.decode(encodeBase64Secret(jwtProperties.secret()));
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateToken(Authentication authentication) {
        UserAuthorizationContext context = new UserAuthorizationContext(
                    authentication.getName(),
                    authentication.getName(),
                    authentication.getName(),
                    authentication.getAuthorities().stream()
                            .map(GrantedAuthority::getAuthority)
                            .toList(),
                    List.of());
        return generateToken(authentication, context, null);
    }

    public String generateToken(
                Authentication authentication,
                UserAuthorizationContext context,
                String activeOrganizationId) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + jwtProperties.expirationMs());

        Set<String> roleSet = new LinkedHashSet<>(context.platformRoles());
        roleSet.add("ROLE_USER");
        UserAuthorizationContext.OrganizationAuthorizationContext activeOrganization = null;
        if (activeOrganizationId != null) {
                activeOrganization = context.organizations().stream()
                        .filter(organization -> organization.organizationId().equals(activeOrganizationId))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Active organization is not present in the user's authorization context"));
                roleSet.addAll(activeOrganization.roles());
        }
        List<String> roles = new ArrayList<>(roleSet);
        String role = roles.stream()
                    .filter(candidate -> !candidate.equals("ROLE_USER"))
                    .findFirst()
                    .orElse("ROLE_USER");
        List<Map<String, Object>> organizations = context.organizations().stream()
                    .map(this::organizationClaim)
                    .toList();

        return Jwts.builder()
                .setSubject(authentication.getName())
                .claim("userId", context.userId())
                .claim("displayName", context.displayName())
                .claim("mustChangePassword", context.mustChangePassword())
                .claim("role", role)
                .claim("roles", roles)
                .claim("orgId", activeOrganizationId)
                .claim("activeOrganizationId", activeOrganizationId)
                .claim("activeOrganization", activeOrganization == null ? null : organizationClaim(activeOrganization))
                .claim("organizations", organizations)
                .claim("platformRoles", context.platformRoles())
                .claim("organizationRoles", activeOrganization == null ? List.of() : activeOrganization.roles())
                .claim("associatedWithOtherOrganization", context.organizations().size() > 1)
                .claim("authorities", roles)
                .setIssuer(jwtProperties.issuer())
                .setIssuedAt(now)
                .setExpiration(expiry)
                .signWith(signingKey, SignatureAlgorithm.HS256)
                .compact();
    }

    private Map<String, Object> organizationClaim(
                UserAuthorizationContext.OrganizationAuthorizationContext organization) {
        Map<String, Object> claim = new LinkedHashMap<>();
        claim.put("organizationId", organization.organizationId());
        claim.put("name", organization.name());
        claim.put("roles", organization.roles());
        claim.put("institutions", organization.institutions().stream()
                    .map(institution -> Map.of(
                            "institutionId", institution.institutionId(),
                            "name", institution.name(),
                            "institutionType", institution.institutionType(),
                            "roles", institution.roles()))
                    .toList());
        return claim;
    }

    public boolean validateToken(String token) {
        try {
            Jwts.parserBuilder()
                    .setSigningKey(signingKey)
                    .requireIssuer(jwtProperties.issuer())
                    .build()
                    .parseClaimsJws(token);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    public String extractUsername(String token) {
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(signingKey)
                .build()
                .parseClaimsJws(token)
                .getBody();
        return claims.getSubject();
    }

    public String extractUserId(String token) {
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(signingKey)
                .build()
                .parseClaimsJws(token)
                .getBody();
        return claims.get("userId", String.class);
    }

    public String extractRole(String token) {
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(signingKey)
                .build()
                .parseClaimsJws(token)
                .getBody();
        return claims.get("role", String.class);
    }

    public String extractOrgId(String token) {
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(signingKey)
                .build()
                .parseClaimsJws(token)
                .getBody();
        return claims.get("orgId", String.class);
    }

    public boolean isAssociatedWithOtherOrganization(String token) {
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(signingKey)
                .build()
                .parseClaimsJws(token)
                .getBody();
        return claims.get("associatedWithOtherOrganization", Boolean.class) != null
                && claims.get("associatedWithOtherOrganization", Boolean.class);
    }

    public List<String> extractAuthorities(String token) {
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(signingKey)
                .build()
                .parseClaimsJws(token)
                .getBody();

        Object roles = claims.get("roles");
        if (roles instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }

        Object authorities = claims.get("authorities");
        if (authorities instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }

        return List.of();
    }

    private String encodeBase64Secret(String secret) {
        if (secret.matches("^[A-Za-z0-9+/=]+$")
                && !secret.getBytes(StandardCharsets.UTF_8).equals(secret.getBytes(StandardCharsets.ISO_8859_1))) {
            return secret;
        }
        return java.util.Base64.getEncoder().encodeToString(secret.getBytes(StandardCharsets.UTF_8));
    }
}
