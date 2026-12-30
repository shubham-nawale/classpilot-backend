package com.classpilot.shared.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseToken;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FirebaseAdminTokenVerifierTest {

    @Test
    void verifiesRevocationAndExtractsTrustedGoogleClaims() throws Exception {
        FirebaseAuth firebaseAuth = org.mockito.Mockito.mock(FirebaseAuth.class);
        FirebaseToken firebaseToken = org.mockito.Mockito.mock(FirebaseToken.class);
        when(firebaseAuth.verifyIdToken("valid-id-token", true)).thenReturn(firebaseToken);
        when(firebaseToken.getUid()).thenReturn("firebase-user-id");
        when(firebaseToken.getClaims()).thenReturn(Map.of(
                "email", "alex@school.edu",
                "email_verified", true,
                "name", "Alex Morgan",
                "firebase", Map.of("sign_in_provider", "google.com")));

        FirebaseIdentityClaims claims = new FirebaseAdminTokenVerifier(firebaseAuth).verify("valid-id-token");

        assertEquals("firebase-user-id", claims.uid());
        assertEquals("google.com", claims.providerId());
        assertEquals("alex@school.edu", claims.email());
        assertEquals(true, claims.emailVerified());
        assertEquals("Alex Morgan", claims.displayName());
        verify(firebaseAuth).verifyIdToken("valid-id-token", true);
    }
}
