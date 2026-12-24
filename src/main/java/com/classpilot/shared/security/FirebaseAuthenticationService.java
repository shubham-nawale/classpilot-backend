package com.classpilot.shared.security;

import com.classpilot.shared.identity.domain.enums.UserStatus;
import com.classpilot.shared.identity.domain.model.FirebaseIdentity;
import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.infrastructure.persistence.repository.FirebaseIdentityRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class FirebaseAuthenticationService {

    private final FirebaseTokenVerifier firebaseTokenVerifier;
    private final FirebaseIdentityRepository firebaseIdentityRepository;
    private final UserRepository userRepository;
    private final JwtTokenService jwtTokenService;
    private final AuthorizationContextService authorizationContextService;

    public FirebaseAuthenticationService(
            FirebaseTokenVerifier firebaseTokenVerifier,
            FirebaseIdentityRepository firebaseIdentityRepository,
            UserRepository userRepository,
            JwtTokenService jwtTokenService,
            AuthorizationContextService authorizationContextService) {
        this.firebaseTokenVerifier = firebaseTokenVerifier;
        this.firebaseIdentityRepository = firebaseIdentityRepository;
        this.userRepository = userRepository;
        this.jwtTokenService = jwtTokenService;
        this.authorizationContextService = authorizationContextService;
    }

    @Transactional
    public Map<String, String> authenticate(String idToken) {
        FirebaseIdentityClaims claims = firebaseTokenVerifier.verify(idToken);
        if (claims.uid() == null || claims.uid().isBlank()
                || !("google.com".equals(claims.providerId()) || "phone".equals(claims.providerId()))) {
            throw new BadCredentialsException("Unsupported Firebase identity provider");
        }

        FirebaseIdentity identity = firebaseIdentityRepository.findById(claims.uid())
                .orElseGet(() -> createIdentity(claims));
        User user = identity.getUser();
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new DisabledException("Account is disabled");
        }

        var authentication = new UsernamePasswordAuthenticationToken(
                user.getUsername(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
        UserAuthorizationContext authorizationContext = authorizationContextService.load(authentication);
        String activeOrganizationId = authorizationContext.organizations().size() == 1
                ? authorizationContext.organizations().get(0).organizationId()
                : null;
        String jwt = jwtTokenService.generateToken(
                authentication,
                authorizationContext,
                activeOrganizationId);
        return Map.of(
                "token", jwt,
                "tokenType", "Bearer",
                "username", user.getUsername(),
                "displayName", user.getDisplayName());
    }

    private FirebaseIdentity createIdentity(FirebaseIdentityClaims claims) {
        String email = claims.emailVerified() ? normalizeEmail(claims.email()) : null;
        if (email != null && userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This email is already registered. Sign in with the existing account instead.");
        }

        String username = createUsername(claims.uid());
        String displayName = resolveDisplayName(claims.displayName(), email);
        try {
            User user = userRepository.saveAndFlush(new User(username, email, displayName));
            return firebaseIdentityRepository.saveAndFlush(
                    new FirebaseIdentity(claims.uid(), user, claims.providerId()));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This Firebase account could not be linked to a ClassPilot account",
                    exception);
        }
    }

    private String createUsername(String firebaseUid) {
        String hash = UUID.nameUUIDFromBytes(firebaseUid.getBytes(StandardCharsets.UTF_8))
                .toString()
                .replace("-", "");
        String base = "firebase-" + hash;
        String username = base;
        int suffix = 1;
        while (userRepository.existsByUsername(username)) {
            username = base + "-" + suffix++;
        }
        return username;
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank() || email.length() > 254 || !email.contains("@")) {
            return null;
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        int atIndex = normalized.indexOf('@');
        return atIndex > 0 && atIndex < normalized.length() - 1 ? normalized : null;
    }

    private String resolveDisplayName(String displayName, String email) {
        String resolved = displayName == null || displayName.isBlank()
                ? (email == null ? "ClassPilot Learner" : email.substring(0, email.indexOf('@')))
                : displayName.trim();
        if (resolved.isBlank()) {
            return "ClassPilot Learner";
        }
        return resolved.length() > 150 ? resolved.substring(0, 150) : resolved;
    }
}
