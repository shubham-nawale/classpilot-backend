package com.classpilot.organization.presentation.rest;

import com.classpilot.organization.application.service.SchoolClassService;
import com.classpilot.organization.domain.model.SchoolClass;
import com.classpilot.organization.domain.model.SchoolSection;
import com.classpilot.shared.api.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class SchoolClassController {

    private final SchoolClassService schoolClassService;

    public SchoolClassController(SchoolClassService schoolClassService) {
        this.schoolClassService = schoolClassService;
    }

    @PostMapping("/institutions/{institutionId}/classes")
    public ResponseEntity<ApiResponse<ClassResponse>> create(
            @PathVariable String institutionId,
            @Valid @RequestBody CreateClassRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        SchoolClass schoolClass = schoolClassService.create(institutionId, request.name(), request.code());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                toResponse(schoolClass), "Class created successfully", correlationId));
    }

    @GetMapping("/role-requests/institutions/{institutionId}/classes")
    public ResponseEntity<ApiResponse<List<SchoolClassService.ClassSummary>>> listForRoleRequest(
            @PathVariable String institutionId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                schoolClassService.listActiveClasses(institutionId), "Classes retrieved successfully", correlationId));
    }

    @PostMapping("/classes/{classId}/sections")
    public ResponseEntity<ApiResponse<SectionResponse>> createSection(
            @PathVariable String classId,
            @Valid @RequestBody CreateSectionRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        SchoolSection section = schoolClassService.createSection(classId, request.name(), request.code());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                new SectionResponse(
                        section.getId(), classId, section.getName(), section.getCode(), section.getStatus()),
                "Section created successfully", correlationId));
    }

    @GetMapping("/role-requests/classes/{classId}/sections")
    public ResponseEntity<ApiResponse<List<SchoolClassService.SectionSummary>>> listSections(
            @PathVariable String classId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                schoolClassService.listActiveSections(classId),
                "Sections retrieved successfully",
                correlationId));
    }

    @PostMapping("/classes/{classId}/teachers")
    public ResponseEntity<ApiResponse<Void>> assignTeacher(
            @PathVariable String classId,
            @Valid @RequestBody AssignTeacherRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        schoolClassService.assignTeacher(
                classId,
                request.teacherUserId(),
                Boolean.TRUE.equals(request.classTeacher()),
                request.sectionId(),
                request.teachingSubject());
        return ResponseEntity.ok(ApiResponse.success(null, "Teacher assigned successfully", correlationId));
    }

    private ClassResponse toResponse(SchoolClass schoolClass) {
        return new ClassResponse(
                schoolClass.getId(),
                schoolClass.getInstitution().getId(),
                schoolClass.getName(),
                schoolClass.getCode(),
                schoolClass.getStatus(),
                schoolClass.getCreatedAt());
    }

    public record CreateClassRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 50)
            @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9 _-]*$") String code) {
    }

    public record AssignTeacherRequest(
            @NotBlank @Size(max = 36) String teacherUserId,
            Boolean classTeacher,
            @Size(max = 36) String sectionId,
            @Size(max = 100) String teachingSubject) {
    }

    public record CreateSectionRequest(
            @NotBlank @Size(max = 80) String name,
            @NotBlank @Size(max = 30)
            @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9 _-]*$") String code) {
    }

    public record SectionResponse(String id, String classId, String name, String code, String status) {
    }

    public record ClassResponse(
            String id,
            String institutionId,
            String name,
            String code,
            String status,
            Instant createdAt) {
    }
}
