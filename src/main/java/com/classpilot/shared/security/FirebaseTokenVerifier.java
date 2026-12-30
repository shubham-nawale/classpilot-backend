package com.classpilot.shared.security;

import org.springframework.security.core.AuthenticationException;

public interface FirebaseTokenVerifier {

    FirebaseIdentityClaims verify(String idToken) throws AuthenticationException;
}
