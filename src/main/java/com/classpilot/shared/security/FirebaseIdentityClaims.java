package com.classpilot.shared.security;

public record FirebaseIdentityClaims(
        String uid,
        String providerId,
        String email,
        boolean emailVerified,
        String displayName) {
}
