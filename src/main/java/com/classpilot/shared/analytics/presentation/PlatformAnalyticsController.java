package com.classpilot.shared.analytics.presentation;

import com.classpilot.shared.analytics.application.PlatformAnalyticsService;
import com.classpilot.shared.analytics.application.dto.PlatformAnalytics;
import com.classpilot.shared.api.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/analytics")
public class PlatformAnalyticsController {

    private final PlatformAnalyticsService platformAnalyticsService;

    public PlatformAnalyticsController(PlatformAnalyticsService platformAnalyticsService) {
        this.platformAnalyticsService = platformAnalyticsService;
    }

    @GetMapping("/platform")
    @PreAuthorize("hasAuthority('ROLE_SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<PlatformAnalytics>> getPlatformAnalytics(
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                platformAnalyticsService.getPlatformAnalytics(),
                "Platform analytics retrieved",
                correlationId));
    }
}
