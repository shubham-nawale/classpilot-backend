package com.classpilot.shared.security;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "classpilot.firebase.enabled", havingValue = "true")
public class FirebaseAdminTokenVerifier implements FirebaseTokenVerifier {

    private final FirebaseAuth firebaseAuth;

    public FirebaseAdminTokenVerifier(FirebaseAuth firebaseAuth) {
        this.firebaseAuth = firebaseAuth;
    }

    @Override
    public FirebaseIdentityClaims verify(String idToken) {
        try {
            FirebaseToken token = firebaseAuth.verifyIdToken(idToken, true);
            Object firebaseClaim = token.getClaims().get("firebase");
            if (!(firebaseClaim instanceof Map<?, ?> firebaseDetails)) {
                throw new BadCredentialsException("Firebase provider claim is missing");
            }

            String providerId = stringClaim(firebaseDetails.get("sign_in_provider"));
            String email = stringClaim(token.getClaims().get("email"));
            boolean emailVerified = Boolean.TRUE.equals(token.getClaims().get("email_verified"));
            String displayName = stringClaim(token.getClaims().get("name"));

            return new FirebaseIdentityClaims(token.getUid(), providerId, email, emailVerified, displayName);
        } catch (FirebaseAuthException exception) {
            throw new BadCredentialsException("Invalid Firebase authentication token", exception);
        }
    }

    private String stringClaim(Object value) {
        return value instanceof String claim ? claim : null;
    }
}
