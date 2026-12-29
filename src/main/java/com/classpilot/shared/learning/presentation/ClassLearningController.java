package com.classpilot.shared.learning.presentation;

import com.classpilot.shared.api.ApiResponse;
import com.classpilot.shared.learning.application.ClassLearningService;
import com.classpilot.shared.learning.application.ClassLearningService.AchievementEntry;
import com.classpilot.shared.learning.application.ClassLearningService.AchievementInput;
import com.classpilot.shared.learning.application.ClassLearningService.AssessmentEntry;
import com.classpilot.shared.learning.application.ClassLearningService.AssessmentInput;
import com.classpilot.shared.learning.application.ClassLearningService.AttendanceEntry;
import com.classpilot.shared.learning.application.ClassLearningService.AttendanceInput;
import com.classpilot.shared.learning.application.ClassLearningService.ClassDashboard;
import com.classpilot.shared.learning.application.ClassLearningService.ClassOption;
import com.classpilot.shared.learning.application.ClassLearningService.AssignedClassOption;
import com.classpilot.shared.learning.application.ClassLearningService.MyLearningData;
import com.classpilot.shared.learning.application.ClassLearningService.ResultEntry;
import com.classpilot.shared.learning.application.ClassLearningService.ResultInput;
import com.classpilot.shared.learning.application.ClassLearningService.StudentClassDetails;
import com.classpilot.shared.learning.application.ClassLearningService.StudentSummary;
import com.classpilot.shared.learning.domain.AttendanceStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ClassLearningController {

    private final ClassLearningService classLearningService;

    public ClassLearningController(ClassLearningService classLearningService) {
        this.classLearningService = classLearningService;
    }

    @GetMapping("/teachers/me/classes")
    @PreAuthorize("hasAuthority('ROLE_TEACHER')")
    public ResponseEntity<ApiResponse<List<AssignedClassOption>>> assignedClasses(
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                classLearningService.listAssignedClasses(), "Assigned classes retrieved", correlationId));
    }

    @GetMapping("/institutions/{institutionId}/learning/classes")
    @PreAuthorize("@organizationAuthorization.canManageInstitutionClasses(#p0)")
    public ResponseEntity<ApiResponse<List<ClassOption>>> institutionClasses(
            @PathVariable String institutionId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                classLearningService.listInstitutionClasses(institutionId),
                "Institution classes retrieved",
                correlationId));
    }

    @GetMapping("/organizations/{organizationId}/learning/classes")
    @PreAuthorize("@organizationAuthorization.canManage(#p0)")
    public ResponseEntity<ApiResponse<List<ClassOption>>> organizationClasses(
            @PathVariable String organizationId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                classLearningService.listOrganizationClasses(organizationId),
                "Organization classes retrieved",
                correlationId));
    }

    @GetMapping("/classes/{classId}/dashboard")
    public ResponseEntity<ApiResponse<ClassDashboard>> dashboard(
            @PathVariable String classId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                classLearningService.dashboard(classId), "Class dashboard retrieved", correlationId));
    }

    @GetMapping("/classes/{classId}/students")
    public ResponseEntity<ApiResponse<List<StudentSummary>>> roster(
            @PathVariable String classId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                classLearningService.roster(classId), "Class roster retrieved", correlationId));
    }

    @GetMapping("/classes/{classId}/students/{studentId}")
    public ResponseEntity<ApiResponse<StudentClassDetails>> studentDetails(
            @PathVariable String classId,
            @PathVariable String studentId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                classLearningService.studentDetails(classId, studentId),
                "Student class details retrieved",
                correlationId));
    }

    @GetMapping("/classes/{classId}/attendance")
    public ResponseEntity<ApiResponse<List<AttendanceEntry>>> attendance(
            @PathVariable String classId,
            @RequestParam(required = false) LocalDate date,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                classLearningService.attendance(classId, date), "Class attendance retrieved", correlationId));
    }

    @PutMapping("/classes/{classId}/attendance")
    public ResponseEntity<ApiResponse<List<AttendanceEntry>>> recordAttendance(
            @PathVariable String classId,
            @Valid @RequestBody AttendanceRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                classLearningService.recordAttendance(
                        classId, request.date(), request.entries().stream().map(AttendanceRequestEntry::toInput).toList()),
                "Class attendance saved",
                correlationId));
    }

    @GetMapping("/classes/{classId}/assessments")
    public ResponseEntity<ApiResponse<List<AssessmentEntry>>> assessments(
            @PathVariable String classId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                classLearningService.assessments(classId), "Class assessments retrieved", correlationId));
    }

    @PostMapping("/classes/{classId}/assessments")
    public ResponseEntity<ApiResponse<AssessmentEntry>> createAssessment(
            @PathVariable String classId,
            @Valid @RequestBody AssessmentRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        AssessmentEntry result = classLearningService.createAssessment(
                classId,
                request.title(),
                request.description(),
                request.date(),
                request.maximumScore(),
                request.sectionId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                result, "Assessment created", correlationId));
    }

    @GetMapping("/classes/{classId}/assessments/{assessmentId}/results")
    public ResponseEntity<ApiResponse<List<ResultEntry>>> results(
            @PathVariable String classId,
            @PathVariable String assessmentId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                classLearningService.results(classId, assessmentId), "Assessment results retrieved", correlationId));
    }

    @PutMapping("/classes/{classId}/assessments/{assessmentId}/results")
    public ResponseEntity<ApiResponse<List<ResultEntry>>> recordResults(
            @PathVariable String classId,
            @PathVariable String assessmentId,
            @Valid @RequestBody ResultsRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                classLearningService.recordResults(
                        classId, assessmentId, request.results().stream().map(ResultRequest::toInput).toList()),
                "Assessment results saved",
                correlationId));
    }

    @GetMapping("/classes/{classId}/achievements")
    public ResponseEntity<ApiResponse<List<AchievementEntry>>> achievements(
            @PathVariable String classId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                classLearningService.achievements(classId), "Class achievements retrieved", correlationId));
    }

    @PostMapping("/classes/{classId}/achievements")
    public ResponseEntity<ApiResponse<AchievementEntry>> addAchievement(
            @PathVariable String classId,
            @Valid @RequestBody AchievementRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        AchievementEntry result = classLearningService.addAchievement(
                classId,
                request.studentId(),
                request.title(),
                request.category(),
                request.description(),
                request.date());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                result, "Student achievement recorded", correlationId));
    }

    @GetMapping("/students/me/learning")
    @PreAuthorize("hasAuthority('ROLE_STUDENT')")
    public ResponseEntity<ApiResponse<MyLearningData>> myLearning(
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                classLearningService.myLearning(), "Your learning records retrieved", correlationId));
    }

    public record AttendanceRequest(
            @NotNull LocalDate date,
            @NotEmpty List<@Valid AttendanceRequestEntry> entries) {
    }

    public record AttendanceRequestEntry(
            @NotBlank @Size(max = 36) String studentId,
            @NotNull AttendanceStatus status,
            @Size(max = 300) String note) {
        private AttendanceInput toInput() {
            return new AttendanceInput(studentId, status, note);
        }
    }

    public record AssessmentRequest(
            @NotBlank @Size(max = 120) String title,
            @Size(max = 500) String description,
            @NotNull LocalDate date,
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 6, fraction = 2) BigDecimal maximumScore,
            @Size(max = 36) String sectionId) {
    }

    public record ResultsRequest(@NotEmpty List<@Valid ResultRequest> results) {
    }

    public record ResultRequest(
            @NotBlank @Size(max = 36) String studentId,
            @NotNull @DecimalMin(value = "0.00") @Digits(integer = 6, fraction = 2) BigDecimal score,
            @Size(max = 500) String feedback) {
        private ResultInput toInput() {
            return new ResultInput(studentId, score, feedback);
        }
    }

    public record AchievementRequest(
            @NotBlank @Size(max = 36) String studentId,
            @NotBlank @Size(max = 120) String title,
            @NotBlank @Size(max = 40) String category,
            @Size(max = 1000) String description,
            @NotNull LocalDate date) {
        private AchievementInput toInput() {
            return new AchievementInput(studentId, title, category, description, date);
        }
    }
}
