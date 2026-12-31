package com.classpilot.shared.role.presentation;

import com.classpilot.shared.api.ApiResponse;
import com.classpilot.shared.role.application.RoleRequestService;
import com.classpilot.shared.role.application.RoleRequestService.InstitutionSummary;
import com.classpilot.shared.role.application.RoleRequestService.OrganizationSummary;
import com.classpilot.shared.role.application.RoleRequestService.RequestDetails;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/role-requests")
public class RoleRequestController {

    private final RoleRequestService roleRequestService;

    public RoleRequestController(RoleRequestService roleRequestService) {
        this.roleRequestService = roleRequestService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<RequestDetails>> submit(
            Authentication authentication,
            @Valid @RequestBody SubmitRoleRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        RequestDetails details = roleRequestService.submit(
                authentication,
                new RoleRequestService.SubmitRequest(
                        request.organizationId(), request.role(), request.institutionId(),
                        request.classId(), request.sectionId(), request.message(),
                        request.studentDateOfBirth(), request.studentGender(),
                        request.guardianName(), request.guardianRelationship(),
                        request.guardianPhone(), request.guardianEmail()));
        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(details, "Role request submitted", correlationId));
    }

    @GetMapping("/mine")
    public ResponseEntity<ApiResponse<List<RequestDetails>>> mine(
            Authentication authentication,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                roleRequestService.mine(authentication), "Your role requests", correlationId));
    }

    @PatchMapping("/{requestId}")
    public ResponseEntity<ApiResponse<RequestDetails>> update(
            Authentication authentication,
            @PathVariable String requestId,
            @Valid @RequestBody UpdateRoleRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                roleRequestService.update(
                        authentication,
                        requestId,
                        new RoleRequestService.UpdateRequest(
                                request.organizationId(),
                                request.role(),
                                request.institutionId(),
                                request.classId(),
                                request.sectionId(),
                                request.expectedVersion(),
                                request.studentDateOfBirth(),
                                request.studentGender(),
                                request.guardianName(),
                                request.guardianRelationship(),
                                request.guardianPhone(),
                                request.guardianEmail())),
                "Role request updated", correlationId));
    }

    @GetMapping("/inbox")
    public ResponseEntity<ApiResponse<List<RequestDetails>>> inbox(
            Authentication authentication,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                roleRequestService.inbox(authentication), "Requests awaiting your review", correlationId));
    }

    @GetMapping("/organization-admin")
    public ResponseEntity<ApiResponse<List<RequestDetails>>> organizationAdminRequests(
            Authentication authentication,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                roleRequestService.organizationAdminRequests(authentication),
                "All organization administrator requests",
                correlationId));
    }

    @GetMapping("/organizations")
    public ResponseEntity<ApiResponse<List<OrganizationSummary>>> organizations(
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                roleRequestService.activeOrganizations(),
                "Active organizations retrieved", correlationId));
    }

    @GetMapping("/organizations/{organizationId}/institutions")
    public ResponseEntity<ApiResponse<List<InstitutionSummary>>> institutions(
            @PathVariable String organizationId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                roleRequestService.institutionsForOrganization(organizationId),
                "Active institutions retrieved", correlationId));
    }

    @PostMapping("/{requestId}/messages")
    public ResponseEntity<ApiResponse<RequestDetails>> addMessage(
            Authentication authentication,
            @PathVariable String requestId,
            @Valid @RequestBody RequestMessage request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                roleRequestService.addMessage(authentication, requestId, request.message()),
                "Message added to role request", correlationId));
    }

    @PostMapping("/{requestId}/review")
    public ResponseEntity<ApiResponse<RequestDetails>> review(
            Authentication authentication,
            @PathVariable String requestId,
            @Valid @RequestBody ReviewRoleRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                roleRequestService.review(
                        authentication,
                        requestId,
                        new RoleRequestService.ReviewRequest(
                                request.decision(), request.message(), request.expectedVersion())),
                "Role request reviewed", correlationId));
    }

    public record SubmitRoleRequest(
            @NotBlank @Size(max = 36) String organizationId,
            @NotBlank @Pattern(regexp = "(?i)ORGANIZATION_ADMIN|INSTITUTION_ADMIN|TEACHER|STUDENT|PARENT") String role,
            @Size(max = 36) String institutionId,
            @Size(max = 36) String classId,
            @Size(max = 36) String sectionId,
            @Size(max = 2000) String message,
            LocalDate studentDateOfBirth,
            @Size(max = 30) String studentGender,
            @Size(max = 150) String guardianName,
            @Size(max = 40) String guardianRelationship,
            @Size(max = 30) String guardianPhone,
            @Size(max = 254) String guardianEmail) {
    }

    public record RequestMessage(@NotBlank @Size(max = 2000) String message) {
    }

    public record UpdateRoleRequest(
            @NotBlank @Size(max = 36) String organizationId,
            @NotBlank @Pattern(regexp = "(?i)ORGANIZATION_ADMIN|INSTITUTION_ADMIN|TEACHER|STUDENT|PARENT") String role,
            @Size(max = 36) String institutionId,
            @Size(max = 36) String classId,
            @Size(max = 36) String sectionId,
            @NotNull Long expectedVersion,
            LocalDate studentDateOfBirth,
            @Size(max = 30) String studentGender,
            @Size(max = 150) String guardianName,
            @Size(max = 40) String guardianRelationship,
            @Size(max = 30) String guardianPhone,
            @Size(max = 254) String guardianEmail) {
    }

    public record ReviewRoleRequest(
            @NotBlank @Pattern(regexp = "(?i)APPROVE|DECLINE|REQUEST_INFORMATION") String decision,
            @NotBlank @Size(max = 2000) String message,
            @NotNull Long expectedVersion) {
    }
}
