package com.classpilot.shared.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TenantContextFilterTest {

    private final ExposedTenantContextFilter filter = new ExposedTenantContextFilter();
    private final HttpServletRequest request = mock(HttpServletRequest.class);
    private final HttpServletResponse response = mock(HttpServletResponse.class);
    private final FilterChain chain = (req, res) ->
            assertEquals("org-from-jwt", TenantContext.getCurrentTenantId());

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    @Test
    void jwtTenantTakesPrecedenceOverAnUntrustedTenantHeader() throws ServletException, IOException {
        when(request.getAttribute(TenantContextFilter.JWT_AUTHENTICATED_ATTRIBUTE)).thenReturn(Boolean.TRUE);
        when(request.getAttribute(TenantContextFilter.JWT_TENANT_ATTRIBUTE)).thenReturn("org-from-jwt");
        when(request.getHeader(TenantContextFilter.HEADER_NAME)).thenReturn("other-org");

        filter.doFilterInternalForTest(request, response, chain);

        verify(response).setHeader(TenantContextFilter.HEADER_NAME, "org-from-jwt");
    }

    @Test
    void jwtWithoutActiveOrganizationCannotAdoptTenantFromHeader() throws ServletException, IOException {
        when(request.getAttribute(TenantContextFilter.JWT_AUTHENTICATED_ATTRIBUTE)).thenReturn(Boolean.TRUE);
        when(request.getHeader(TenantContextFilter.HEADER_NAME)).thenReturn("other-org");
        FilterChain noTenantChain = (req, res) ->
                assertEquals(TenantContext.DEFAULT_TENANT_ID, TenantContext.getCurrentTenantId());

        filter.doFilterInternalForTest(request, response, noTenantChain);

        verify(response).setHeader(TenantContextFilter.HEADER_NAME, TenantContext.DEFAULT_TENANT_ID);
    }

    @Test
    void nonJwtRequestsCanUseTenantHeader() throws ServletException, IOException {
        when(request.getHeader(TenantContextFilter.HEADER_NAME)).thenReturn("tenant-42");
        FilterChain tenantChain = (req, res) ->
                assertEquals("tenant-42", TenantContext.getCurrentTenantId());

        filter.doFilterInternalForTest(request, response, tenantChain);

        verify(response).setHeader(TenantContextFilter.HEADER_NAME, "tenant-42");
    }

    private static final class ExposedTenantContextFilter extends TenantContextFilter {
        private void doFilterInternalForTest(
                HttpServletRequest request,
                HttpServletResponse response,
                FilterChain chain) throws ServletException, IOException {
            super.doFilterInternal(request, response, chain);
        }
    }
}
