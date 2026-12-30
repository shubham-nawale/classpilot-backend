package com.classpilot.shared.security;

import com.classpilot.shared.identity.application.dto.RegisterUserRequest;
import com.classpilot.shared.identity.application.service.PasswordManagementService;
import com.classpilot.shared.identity.application.service.UserRegistrationService;
import com.classpilot.shared.api.ApiResponse;
import com.classpilot.shared.identity.domain.model.User;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenService jwtTokenService;
    private final UserRegistrationService userRegistrationService;
    private final FirebaseAuthenticationService firebaseAuthenticationService;
    private final AuthorizationContextService authorizationContextService;
    private final PasswordManagementService passwordManagementService;

    public AuthController(
            AuthenticationManager authenticationManager,
            JwtTokenService jwtTokenService,
            UserRegistrationService userRegistrationService,
            FirebaseAuthenticationService firebaseAuthenticationService,
            AuthorizationContextService authorizationContextService,
            PasswordManagementService passwordManagementService) {
        this.authenticationManager = authenticationManager;
        this.jwtTokenService = jwtTokenService;
        this.userRegistrationService = userRegistrationService;
        this.firebaseAuthenticationService = firebaseAuthenticationService;
        this.authorizationContextService = authorizationContextService;
        this.passwordManagementService = passwordManagementService;
    }

    @PostMapping("/auth/firebase")
    public ResponseEntity<ApiResponse<Map<String, String>>> firebaseLogin(
            @Valid @RequestBody FirebaseLoginRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        try {
            Map<String, String> data = firebaseAuthenticationService.authenticate(request.idToken());
            return ResponseEntity.ok(ApiResponse.success(data, "Authentication successful", correlationId));
        } catch (AuthenticationException ex) {
            String message = "Invalid Firebase authentication token";
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.failure(message, correlationId, List.of(message)));
        }
    }

    @PostMapping("/auth/organization-context")
    public ResponseEntity<ApiResponse<Map<String, String>>> selectOrganizationContext(
            @Valid @RequestBody OrganizationContextRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        UserAuthorizationContext context = authorizationContextService.load(authentication);
        UserAuthorizationContext.OrganizationAuthorizationContext organization =
                authorizationContextService.selectOrganization(context, request.organizationId());
        List<UserAuthorizationContext.OrganizationAuthorizationContext> organizations =
                new ArrayList<>(context.organizations());
        if (organizations.stream().noneMatch(
                member -> member.organizationId().equals(organization.organizationId()))) {
            organizations.add(organization);
        }
        UserAuthorizationContext scopedContext = new UserAuthorizationContext(
                context.userId(),
                context.username(),
                context.displayName(),
                context.platformRoles(),
                organizations,
                context.mustChangePassword());
        String token = jwtTokenService.generateToken(
                authentication,
                scopedContext,
                organization.organizationId());
        return ResponseEntity.ok(ApiResponse.success(
                Map.of(
                        "token", token,
                        "tokenType", "Bearer",
                        "username", context.username(),
                        "organizationId", organization.organizationId(),
                        "organizationName", organization.name()),
                "Organization context selected",
                correlationId));
    }

    @PostMapping("/auth/login")
    public ResponseEntity<ApiResponse<Map<String, String>>> login(
            @Valid @RequestBody LoginRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            String message = "Password must not exceed 72 UTF-8 bytes";
            return ResponseEntity.badRequest()
                    .body(ApiResponse.failure(message, correlationId, List.of(message)));
        }

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.username().trim(), request.password()));

            UserAuthorizationContext authorizationContext = authorizationContextService.load(authentication);
            String activeOrganizationId = authorizationContext.organizations().size() == 1
                    ? authorizationContext.organizations().get(0).organizationId()
                    : null;
            String token = jwtTokenService.generateToken(
                    authentication,
                    authorizationContext,
                    activeOrganizationId);
            return ResponseEntity.ok(ApiResponse.success(
                    Map.of(
                            "token", token,
                            "tokenType", "Bearer",
                            "username", authorizationContext.username(),
                            "displayName", authorizationContext.displayName()),
                    "Authentication successful",
                    correlationId));
        } catch (AuthenticationException ex) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.failure(
                            "Invalid username or password",
                            correlationId,
                            List.of("Invalid username or password")));
        }
    }

    @PostMapping("/auth/password")
    public ResponseEntity<ApiResponse<Map<String, String>>> changeTemporaryPassword(
            Authentication authentication,
            @Valid @RequestBody ChangePasswordRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        passwordManagementService.changeTemporaryPassword(authentication.getName(), request.newPassword());
        UserAuthorizationContext context = authorizationContextService.load(authentication);
        String activeOrganizationId = context.organizations().size() == 1
                ? context.organizations().get(0).organizationId()
                : null;
        String token = jwtTokenService.generateToken(authentication, context, activeOrganizationId);
        return ResponseEntity.ok(ApiResponse.success(
                Map.of("token", token, "tokenType", "Bearer", "username", context.username()),
                "Password updated successfully",
                correlationId));
    }

    @PostMapping("/auth/register")
    public ResponseEntity<ApiResponse<RegisteredUserResponse>> register(
            @Valid @RequestBody RegisterUserRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        User user = userRegistrationService.register(request);
        RegisteredUserResponse response = new RegisteredUserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getDisplayName(),
                user.getStatus().name(),
                user.getCreatedAt());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "User registered successfully", correlationId));
    }

    public record LoginRequest(
            @NotBlank
            @Size(max = 100)
            String username,
            @NotBlank
            @Size(max = 72)
            String password) {
    }

    public record ChangePasswordRequest(
            @NotBlank @Size(min = 8, max = 72) String newPassword) {
    }

    public record FirebaseLoginRequest(
            @NotBlank
            @Size(max = 8192)
            String idToken) {
    }

    public record OrganizationContextRequest(
            @NotBlank
            @Size(max = 36)
            String organizationId) {
    }

    public record RegisteredUserResponse(
            String id,
            String username,
            String email,
            String displayName,
            String status,
            Instant createdAt) {
    }
}
