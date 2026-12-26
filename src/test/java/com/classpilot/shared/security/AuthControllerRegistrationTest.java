package com.classpilot.shared.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.classpilot.shared.api.ApiExceptionHandler;
import com.classpilot.shared.identity.application.dto.RegisterUserRequest;
import com.classpilot.shared.identity.application.service.UserRegistrationService;
import com.classpilot.shared.identity.application.service.PasswordManagementService;
import com.classpilot.shared.identity.domain.model.User;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.server.ResponseStatusException;

class AuthControllerRegistrationTest {

    private final UserRegistrationService userRegistrationService = org.mockito.Mockito.mock(UserRegistrationService.class);
    private final FirebaseAuthenticationService firebaseAuthenticationService =
            org.mockito.Mockito.mock(FirebaseAuthenticationService.class);
    private final AuthorizationContextService authorizationContextService =
            org.mockito.Mockito.mock(AuthorizationContextService.class);
    private final PasswordManagementService passwordManagementService =
            org.mockito.Mockito.mock(PasswordManagementService.class);
    private final AuthenticationManager authenticationManager = org.mockito.Mockito.mock(AuthenticationManager.class);
    private final JwtTokenService jwtTokenService = org.mockito.Mockito.mock(JwtTokenService.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        reset(
                userRegistrationService,
                authenticationManager,
                jwtTokenService,
                firebaseAuthenticationService,
                authorizationContextService,
                passwordManagementService);
        LocalValidatorFactoryBean validatorFactory = new LocalValidatorFactoryBean();
        validatorFactory.afterPropertiesSet();
        AuthController controller = new AuthController(
                authenticationManager,
                jwtTokenService,
                userRegistrationService,
                firebaseAuthenticationService,
                authorizationContextService,
                passwordManagementService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new ApiExceptionHandler())
                .setValidator(validatorFactory)
                .build();
    }

    @Test
    void firebaseLoginExchangesVerifiedIdentityForClassPilotToken() throws Exception {
        when(firebaseAuthenticationService.authenticate("firebase-id-token"))
                .thenReturn(Map.of(
                        "token", "classpilot-jwt",
                        "tokenType", "Bearer",
                        "username", "firebase-user"));

        mockMvc.perform(post("/api/v1/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idToken": "firebase-id-token"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.token").value("classpilot-jwt"))
                .andExpect(jsonPath("$.data.username").value("firebase-user"));
    }

    @Test
    void firebaseLoginReturnsGenericUnauthorizedForInvalidToken() throws Exception {
        when(firebaseAuthenticationService.authenticate("invalid"))
                .thenThrow(new org.springframework.security.authentication.BadCredentialsException(
                        "Sensitive Firebase verification detail"));

        mockMvc.perform(post("/api/v1/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idToken": "invalid"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid Firebase authentication token"))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Sensitive Firebase verification detail"))));
    }

    @Test
    void firebaseLoginRejectsMissingToken() throws Exception {
        mockMvc.perform(post("/api/v1/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idToken": " "
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        verify(firebaseAuthenticationService, never()).authenticate(any());
    }

    @Test
    void loginAuthenticatesAndReturnsBearerToken() throws Exception {
        Authentication authenticated = new UsernamePasswordAuthenticationToken(
                "alex.morgan",
                null,
                java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_USER")));
        when(authenticationManager.authenticate(any(Authentication.class))).thenReturn(authenticated);
        when(authorizationContextService.load(authenticated)).thenReturn(new UserAuthorizationContext(
                "user-id", "alex.morgan", "Alex Morgan", List.of(), List.of()));
        when(jwtTokenService.generateToken(any(), any(), any())).thenReturn("signed-jwt");

        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Correlation-Id", "login-test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": " alex.morgan ",
                                  "password": "secure-password-123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.correlationId").value("login-test"))
                .andExpect(jsonPath("$.data.token").value("signed-jwt"))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"));

        org.mockito.ArgumentCaptor<Authentication> authenticationCaptor =
                org.mockito.ArgumentCaptor.forClass(Authentication.class);
        verify(authenticationManager).authenticate(authenticationCaptor.capture());
        UsernamePasswordAuthenticationToken loginToken =
                (UsernamePasswordAuthenticationToken) authenticationCaptor.getValue();
        org.junit.jupiter.api.Assertions.assertEquals("alex.morgan", loginToken.getPrincipal());
        org.junit.jupiter.api.Assertions.assertEquals("secure-password-123", loginToken.getCredentials());
        verify(jwtTokenService).generateToken(any(), any(), org.mockito.ArgumentMatchers.isNull());
    }

    @Test
    void loginCreatesTokenWithSingleOrganizationRoleContext() throws Exception {
        Authentication authenticated = new UsernamePasswordAuthenticationToken(
                "teacher",
                null,
                List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_USER")));
        UserAuthorizationContext.OrganizationAuthorizationContext organization =
                new UserAuthorizationContext.OrganizationAuthorizationContext(
                        "org-1", "North Academy", List.of("ROLE_TEACHER"), List.of());
        UserAuthorizationContext context = new UserAuthorizationContext(
                "user-1", "teacher", "Taylor Teacher", List.of(), List.of(organization));
        when(authenticationManager.authenticate(any(Authentication.class))).thenReturn(authenticated);
        when(authorizationContextService.load(authenticated)).thenReturn(context);
        when(jwtTokenService.generateToken(authenticated, context, "org-1")).thenReturn("teacher-jwt");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "teacher",
                                  "password": "secure-password-123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").value("teacher-jwt"))
                .andExpect(jsonPath("$.data.username").value("teacher"));

        verify(jwtTokenService).generateToken(authenticated, context, "org-1");
    }

    @Test
    void organizationContextSwitchIssuesTokenForOnlyAuthorizedOrganization() throws Exception {
        Authentication authenticated = new UsernamePasswordAuthenticationToken(
                "alex.morgan",
                null,
                List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_USER")));
        UserAuthorizationContext.OrganizationAuthorizationContext organization =
                new UserAuthorizationContext.OrganizationAuthorizationContext(
                        "org-2", "South Academy", List.of("ROLE_STUDENT"), List.of());
        UserAuthorizationContext context = new UserAuthorizationContext(
                "user-1", "alex.morgan", "Alex Morgan", List.of(), List.of(organization));
        when(authorizationContextService.load(any())).thenReturn(context);
        when(authorizationContextService.selectOrganization(context, "org-2")).thenReturn(organization);
        org.springframework.security.core.context.SecurityContextHolder.getContext()
                .setAuthentication(authenticated);
        when(jwtTokenService.generateToken(
                org.mockito.ArgumentMatchers.eq(authenticated),
                any(UserAuthorizationContext.class),
                org.mockito.ArgumentMatchers.eq("org-2"))).thenReturn("scoped-jwt");

        try {
            mockMvc.perform(post("/api/v1/auth/organization-context")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "organizationId": "org-2"
                                    }
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.token").value("scoped-jwt"))
                    .andExpect(jsonPath("$.data.organizationId").value("org-2"));
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }

        verify(jwtTokenService).generateToken(
                org.mockito.ArgumentMatchers.eq(authenticated),
                any(UserAuthorizationContext.class),
                org.mockito.ArgumentMatchers.eq("org-2"));
    }

    @Test
    void loginReturnsGenericUnauthorizedForBadCredentials() throws Exception {
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("Sensitive internal detail"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "alex.morgan",
                                  "password": "wrong-password"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid username or password"))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Sensitive internal detail"))));
    }

    @Test
    void loginRejectsBlankCredentialsWithoutCallingAuthenticationManager() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": " ",
                                  "password": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Request validation failed"));

        verify(authenticationManager, never()).authenticate(any(Authentication.class));
    }

    @Test
    void loginRejectsPasswordExceedingBcryptUtf8Limit() throws Exception {
        String password = "é".repeat(37);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "alex.morgan",
                                  "password": "%s"
                                }
                                """.formatted(password)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Password must not exceed 72 UTF-8 bytes"));

        verify(authenticationManager, never()).authenticate(any(Authentication.class));
    }

    @Test
    void registersValidRequestAndReturnsSafeUserRepresentation() throws Exception {
        User user = new User("alex.morgan", "alex@school.edu", "Alex Morgan");
        when(userRegistrationService.register(any(RegisterUserRequest.class))).thenReturn(user);

        mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-Correlation-Id", "registration-test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "alex.morgan",
                                  "email": "alex@school.edu",
                                  "displayName": "Alex Morgan",
                                  "password": "secure-password-123"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("User registered successfully"))
                .andExpect(jsonPath("$.correlationId").value("registration-test"))
                .andExpect(jsonPath("$.data.username").value("alex.morgan"))
                .andExpect(jsonPath("$.data.email").value("alex@school.edu"))
                .andExpect(jsonPath("$.data.displayName").value("Alex Morgan"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.password").doesNotExist());

        verify(userRegistrationService).register(new RegisterUserRequest(
                "alex.morgan",
                "alex@school.edu",
                "Alex Morgan",
                "secure-password-123"));
    }

    @Test
    void rejectsInvalidRegistrationFieldsBeforeCallingService() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "bad username!",
                                  "email": "not-an-email",
                                  "displayName": " ",
                                  "password": "short"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Request validation failed"))
                .andExpect(jsonPath("$.errors.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(4)));

        verify(userRegistrationService, never()).register(any());
    }

    @Test
    void mapsDuplicateAccountConflictTo409Response() throws Exception {
        when(userRegistrationService.register(any(RegisterUserRequest.class)))
                .thenThrow(new ResponseStatusException(
                        org.springframework.http.HttpStatus.CONFLICT,
                        "Username is already taken"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "alex.morgan",
                                  "email": "alex@school.edu",
                                  "displayName": "Alex Morgan",
                                  "password": "secure-password-123"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Username is already taken"))
                .andExpect(jsonPath("$.errors[0]").value("Username is already taken"));
    }
}
