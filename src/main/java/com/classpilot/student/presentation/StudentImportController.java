package com.classpilot.student.presentation;

import com.classpilot.shared.api.ApiResponse;
import com.classpilot.student.application.StudentImportService;
import com.classpilot.student.application.StudentImportService.ImportPreview;
import com.classpilot.student.application.StudentImportService.ImportResult;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/institutions/{institutionId}/students/import")
public class StudentImportController {

    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final StudentImportService studentImportService;

    public StudentImportController(StudentImportService studentImportService) {
        this.studentImportService = studentImportService;
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> template(@PathVariable String institutionId) {
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=classpilot-student-import.xlsx")
                .body(studentImportService.workbookTemplate(institutionId));
    }

    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<ImportPreview>> preview(
            @PathVariable String institutionId,
            @RequestPart("file") @NotNull MultipartFile file,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                studentImportService.preview(institutionId, file), "Student import preview validated", correlationId));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<ImportResult>> importStudents(
            @PathVariable String institutionId,
            @RequestPart("file") @NotNull MultipartFile file,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                studentImportService.importStudents(institutionId, file),
                "Student records imported; temporary passwords are shown once",
                correlationId));
    }
}
