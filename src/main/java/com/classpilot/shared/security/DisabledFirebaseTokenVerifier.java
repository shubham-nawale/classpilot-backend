package com.classpilot.shared.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
@ConditionalOnProperty(
        name = "classpilot.firebase.enabled",
        havingValue = "false",
        matchIfMissing = true)
public class DisabledFirebaseTokenVerifier implements FirebaseTokenVerifier {

    @Override
    public FirebaseIdentityClaims verify(String idToken) {
        throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Google and phone sign-in are not configured");
    }
}
