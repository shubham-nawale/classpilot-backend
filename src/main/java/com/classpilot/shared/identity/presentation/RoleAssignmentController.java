package com.classpilot.shared.identity.presentation;

import com.classpilot.shared.api.ApiResponse;
import com.classpilot.shared.identity.application.service.RoleAssignmentService;
import com.classpilot.shared.identity.application.service.RoleAssignmentService.RoleAssignment;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class RoleAssignmentController {

    private final RoleAssignmentService roleAssignmentService;

    public RoleAssignmentController(RoleAssignmentService roleAssignmentService) {
        this.roleAssignmentService = roleAssignmentService;
    }

    @GetMapping("/organizations/{organizationId}/role-assignments")
    public ResponseEntity<ApiResponse<List<RoleAssignment>>> listOrganizationAssignments(
            Authentication authentication,
            @PathVariable String organizationId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                roleAssignmentService.listOrganizationAssignments(authentication, organizationId),
                "Organization role assignments", correlationId));
    }

    @GetMapping("/institutions/{institutionId}/role-assignments")
    public ResponseEntity<ApiResponse<List<RoleAssignment>>> listInstitutionAssignments(
            Authentication authentication,
            @PathVariable String institutionId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                roleAssignmentService.listInstitutionAssignments(authentication, institutionId),
                "Institution role assignments", correlationId));
    }

    @PutMapping("/organizations/{organizationId}/role-assignments/{userId}")
    public ResponseEntity<ApiResponse<RoleAssignment>> updateOrganizationRole(
            Authentication authentication,
            @PathVariable String organizationId,
            @PathVariable String userId,
            @Valid @RequestBody UpdateRoleAssignment request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                roleAssignmentService.updateOrganizationRole(
                        authentication,
                        organizationId,
                        userId,
                        new RoleAssignmentService.UpdateRole(request.role(), request.expectedVersion())),
                "Organization role assignment updated", correlationId));
    }

    @PutMapping("/institutions/{institutionId}/role-assignments/{userId}")
    public ResponseEntity<ApiResponse<RoleAssignment>> updateInstitutionRole(
            Authentication authentication,
            @PathVariable String institutionId,
            @PathVariable String userId,
            @Valid @RequestBody UpdateRoleAssignment request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                roleAssignmentService.updateInstitutionRole(
                        authentication,
                        institutionId,
                        userId,
                        new RoleAssignmentService.UpdateRole(request.role(), request.expectedVersion())),
                "Institution role assignment updated", correlationId));
    }

    @DeleteMapping("/organizations/{organizationId}/role-assignments/{userId}")
    public ResponseEntity<ApiResponse<RoleAssignment>> revokeOrganizationRole(
            Authentication authentication,
            @PathVariable String organizationId,
            @PathVariable String userId,
            @RequestParam @NotNull Long expectedVersion,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                roleAssignmentService.revokeOrganizationRole(
                        authentication, organizationId, userId, expectedVersion),
                "Organization role assignment revoked", correlationId));
    }

    @DeleteMapping("/institutions/{institutionId}/role-assignments/{userId}")
    public ResponseEntity<ApiResponse<RoleAssignment>> revokeInstitutionRole(
            Authentication authentication,
            @PathVariable String institutionId,
            @PathVariable String userId,
            @RequestParam @NotNull Long expectedVersion,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                roleAssignmentService.revokeInstitutionRole(
                        authentication, institutionId, userId, expectedVersion),
                "Institution role assignment revoked", correlationId));
    }

    public record UpdateRoleAssignment(
            @NotBlank @Pattern(regexp = "^[A-Za-z_]+$") @Size(max = 40) String role,
            @NotNull Long expectedVersion) {
    }
}
