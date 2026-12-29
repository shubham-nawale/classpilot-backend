package com.classpilot.student.presentation;

import com.classpilot.shared.api.ApiResponse;
import com.classpilot.student.application.StudentProfileService;
import com.classpilot.student.application.StudentProfileService.AddressInput;
import com.classpilot.student.application.StudentProfileService.GuardianInput;
import com.classpilot.student.application.StudentProfileService.StudentDetails;
import com.classpilot.student.application.StudentProfileService.StudentRosterEntry;
import com.classpilot.student.application.StudentProfileService.UpdateStudent;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/institutions/{institutionId}/students")
public class StudentProfileController {

    private final StudentProfileService studentProfileService;

    public StudentProfileController(StudentProfileService studentProfileService) {
        this.studentProfileService = studentProfileService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<StudentDetails>>> list(
            @PathVariable String institutionId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                studentProfileService.list(institutionId), "Student records retrieved", correlationId));
    }

    @GetMapping("/roster")
    public ResponseEntity<ApiResponse<List<StudentRosterEntry>>> roster(
            @PathVariable String institutionId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                studentProfileService.listRoster(institutionId), "Student roster retrieved", correlationId));
    }

    @PutMapping("/{profileId}")
    public ResponseEntity<ApiResponse<StudentDetails>> update(
            @PathVariable String institutionId,
            @PathVariable String profileId,
            @Valid @RequestBody UpdateStudentRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        StudentDetails result = studentProfileService.update(
                institutionId,
                profileId,
                new UpdateStudent(
                        request.expectedVersion(),
                        request.generalRegisterNumber(),
                        request.dateOfBirth(),
                        request.gender(),
                        request.casteCategory(),
                        request.classId(),
                        request.sectionId(),
                        request.guardians().stream().map(GuardianRequest::toInput).toList(),
                        request.addresses().stream().map(AddressRequest::toInput).toList()));
        return ResponseEntity.ok(ApiResponse.success(result, "Student record updated", correlationId));
    }

    public record UpdateStudentRequest(
            @NotNull Long expectedVersion,
            @Size(max = 80) String generalRegisterNumber,
            LocalDate dateOfBirth,
            @Size(max = 30) String gender,
            @Size(max = 80) String casteCategory,
            @Size(max = 36) String classId,
            @Size(max = 36) String sectionId,
            @NotNull List<@Valid GuardianRequest> guardians,
            @NotNull List<@Valid AddressRequest> addresses) {
    }

    public record GuardianRequest(
            @Size(max = 150) String name,
            @Size(max = 40) String relationship,
            @Size(max = 30) String phone,
            @Size(max = 254) String email,
            boolean primaryContact) {
        private GuardianInput toInput() {
            return new GuardianInput(name, relationship, phone, email, primaryContact);
        }
    }

    public record AddressRequest(
            @Size(max = 30) String type,
            @Size(max = 200) String line1,
            @Size(max = 200) String line2,
            @Size(max = 100) String city,
            @Size(max = 100) String stateOrProvince,
            @Size(max = 20) String postalCode,
            @Size(min = 2, max = 2) String countryCode,
            boolean primaryAddress) {
        private AddressInput toInput() {
            return new AddressInput(
                    type, line1, line2, city, stateOrProvince, postalCode, countryCode, primaryAddress);
        }
    }
}
