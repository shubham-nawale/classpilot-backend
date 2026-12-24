package com.classpilot.shared.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;

class ApiExceptionHandlerTest {

    @Test
    void accessDeniedIsReturnedAsForbiddenInsteadOfInternalServerError() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("X-Correlation-Id")).thenReturn("correlation-id");
        when(request.getRequestURI()).thenReturn("/api/v1/role-requests");

        var response = new ApiExceptionHandler().handleAccessDenied(
                new AccessDeniedException("Only a registered user can submit or comment on a role request"),
                request);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }
}
