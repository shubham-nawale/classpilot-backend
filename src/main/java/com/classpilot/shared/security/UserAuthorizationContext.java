package com.classpilot.shared.security;

import java.util.List;

public record UserAuthorizationContext(
        String userId,
        String username,
        String displayName,
        List<String> platformRoles,
        List<OrganizationAuthorizationContext> organizations) {

    public record OrganizationAuthorizationContext(
            String organizationId,
            String name,
            List<String> roles,
            List<InstitutionAuthorizationContext> institutions) {
    }

    public record InstitutionAuthorizationContext(
            String institutionId,
            String name,
            List<String> roles) {
    }
}
