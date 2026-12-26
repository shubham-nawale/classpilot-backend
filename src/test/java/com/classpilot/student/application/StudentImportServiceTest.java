package com.classpilot.student.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.classpilot.organization.domain.enums.InstitutionType;
import com.classpilot.organization.domain.model.Institution;
import com.classpilot.organization.domain.model.Organization;
import com.classpilot.organization.domain.model.SchoolClass;
import com.classpilot.organization.domain.model.SchoolSection;
import com.classpilot.organization.domain.repository.InstitutionRepository;
import com.classpilot.organization.domain.repository.SchoolClassRepository;
import com.classpilot.organization.domain.repository.SchoolSectionRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassStudentMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.InstitutionMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserCredentialRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import com.classpilot.shared.security.OrganizationAuthorization;
import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.student.domain.model.StudentProfile;
import com.classpilot.student.infrastructure.StudentGuardianRepository;
import com.classpilot.student.infrastructure.StudentProfileRepository;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import static org.mockito.Mockito.lenient;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class StudentImportServiceTest {

    @Mock private InstitutionRepository institutionRepository;
    @Mock private SchoolClassRepository schoolClassRepository;
    @Mock private SchoolSectionRepository schoolSectionRepository;
    @Mock private UserRepository userRepository;
    @Mock private UserCredentialRepository userCredentialRepository;
    @Mock private InstitutionMembershipRepository institutionMembershipRepository;
    @Mock private ClassStudentMembershipRepository classStudentMembershipRepository;
    @Mock private StudentGuardianRepository studentGuardianRepository;
    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private StudentProfileService studentProfileService;
    @Mock private OrganizationAuthorization organizationAuthorization;
    @Mock private PasswordEncoder passwordEncoder;

    private StudentImportService service;
    private Institution institution;
    private SchoolClass schoolClass;
    private SchoolSection section;

    @BeforeEach
    void setUp() {
        service = new StudentImportService(
                institutionRepository,
                schoolClassRepository,
                schoolSectionRepository,
                userRepository,
                userCredentialRepository,
                institutionMembershipRepository,
                classStudentMembershipRepository,
                studentGuardianRepository,
                studentProfileRepository,
                studentProfileService,
                organizationAuthorization,
                passwordEncoder);
        Organization organization = new Organization("North Academy", "NORTH");
        institution = new Institution(organization, "North Campus", "NORTH", InstitutionType.SCHOOL);
        schoolClass = new SchoolClass(institution, "Grade 8", "G8");
        section = new SchoolSection(schoolClass, "Division A", "A");

        lenient().when(institutionRepository.findById(institution.getId()))
                .thenReturn(java.util.Optional.of(institution));
        lenient().when(organizationAuthorization.canManageInstitutionClasses(institution.getId())).thenReturn(true);
        lenient().when(schoolClassRepository.findByInstitution_IdAndCodeIgnoreCase(institution.getId(), "G8"))
                .thenReturn(java.util.Optional.of(schoolClass));
        lenient().when(schoolSectionRepository.findBySchoolClass_IdAndCodeIgnoreCase(schoolClass.getId(), "A"))
                .thenReturn(java.util.Optional.of(section));
    }

    @Test
    void previewFlagsDuplicateStudentRowsWithTheEarlierWorkbookRow() throws IOException {
        when(studentProfileRepository.existsByInstitution_IdAndStudent_DisplayNameIgnoreCaseAndDateOfBirth(
                institution.getId(), "Jordan Student", java.time.LocalDate.of(2011, 4, 12)))
                .thenReturn(false);
        when(studentGuardianRepository.findPhonesByInstitutionAndStudentName(
                institution.getId(), "Jordan Student"))
                .thenReturn(List.of());
        var preview = service.preview(institution.getId(), workbook(List.of(
                studentRow("Jordan Student"),
                studentRow("  jordan   student "))));

        assertEquals(2, preview.totalRows());
        assertEquals(1, preview.validRows(), preview.toString());
        assertEquals(1, preview.invalidRows());
        assertTrue(preview.rows().get(1).errors().stream()
                .anyMatch(error -> error.contains("duplicate student") && error.contains("row 2")));
    }

    @Test
    void postmanWorkbookFixturesAreAcceptedAndDetectDuplicateRows() throws IOException {
        SchoolClass standardFive = new SchoolClass(institution, "Standard 5", "STD-5");
        SchoolSection divisionA = new SchoolSection(standardFive, "Division A", "A");
        when(schoolClassRepository.findByInstitution_IdAndCodeIgnoreCase(institution.getId(), "STD-5"))
                .thenReturn(java.util.Optional.of(standardFive));
        when(schoolSectionRepository.findBySchoolClass_IdAndCodeIgnoreCase(standardFive.getId(), "A"))
                .thenReturn(java.util.Optional.of(divisionA));
        when(studentGuardianRepository.findPhonesByInstitutionAndStudentName(
                institution.getId(), "Postman Import Student"))
                .thenReturn(List.of());

        var validPreview = service.preview(institution.getId(), postmanWorkbook("students-valid.xlsx"));
        var duplicatePreview = service.preview(institution.getId(), postmanWorkbook("students-duplicate.xlsx"));

        assertEquals(1, validPreview.validRows());
        assertEquals(0, validPreview.invalidRows());
        assertEquals(1, duplicatePreview.validRows());
        assertEquals(1, duplicatePreview.invalidRows());
    }

    @Test
    void previewFlagsStudentsAlreadyRegisteredInTheInstitution() throws IOException {
        when(studentProfileRepository.existsByInstitution_IdAndStudent_DisplayNameIgnoreCaseAndDateOfBirth(
                institution.getId(), "Jordan Student", java.time.LocalDate.of(2011, 4, 12)))
                .thenReturn(true);

        var preview = service.preview(
                institution.getId(), workbook(List.of(studentRow("Jordan Student"))));

        assertEquals(0, preview.validRows());
        assertEquals(1, preview.invalidRows());
        assertTrue(preview.rows().get(0).errors().stream()
                .anyMatch(error -> error.contains("already exists in this institution")));
    }

    @Test
    void previewFlagsExistingStudentsWhenNameAndGuardianPhoneMatchDespiteDateDifferences() throws IOException {
        when(studentGuardianRepository.findPhonesByInstitutionAndStudentName(
                institution.getId(), "Jordan Student"))
                .thenReturn(List.of("+91 1234567890"));
        when(studentProfileRepository.existsByInstitution_IdAndStudent_DisplayNameIgnoreCaseAndDateOfBirth(
                institution.getId(), "Jordan Student", java.time.LocalDate.of(2012, 4, 12)))
                .thenReturn(false);

        var preview = service.preview(institution.getId(), workbook(List.of(
                studentRow("Jordan Student", "2012-04-12", "+911234567890"))));

        assertEquals(0, preview.validRows());
        assertTrue(preview.rows().get(0).errors().stream()
                .anyMatch(error -> error.contains("name and guardian phone already exists")));
    }

    @Test
    void previewFlagsEmailAndRegisterNumberAlreadyUsedInTheInstitution() throws IOException {
        when(userRepository.existsByEmailIgnoreCase("jordan@example.test")).thenReturn(true);
        when(studentProfileRepository.existsByInstitution_IdAndGeneralRegisterNumberIgnoreCase(
                institution.getId(), "GRN-77"))
                .thenReturn(true);

        var preview = service.preview(institution.getId(), workbook(List.of(
                studentRow("Jordan Student", "2011-04-12", "+911234567890", "jordan@example.test", "GRN-77"))));

        assertEquals(0, preview.validRows());
        assertTrue(preview.rows().get(0).errors().stream()
                .anyMatch(error -> error.contains("Student email is already used")));
        assertTrue(preview.rows().get(0).errors().stream()
                .anyMatch(error -> error.contains("General register number is duplicated")));
    }

    @Test
    void importRevalidatesDuplicatesAndCreatesNoAccounts() throws IOException {
        when(studentProfileRepository.existsByInstitution_IdAndStudent_DisplayNameIgnoreCaseAndDateOfBirth(
                institution.getId(), "Jordan Student", java.time.LocalDate.of(2011, 4, 12)))
                .thenReturn(false);
        when(studentGuardianRepository.findPhonesByInstitutionAndStudentName(
                institution.getId(), "Jordan Student"))
                .thenReturn(List.of());
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> service.importStudents(
                institution.getId(),
                workbook(List.of(studentRow("Jordan Student"), studentRow("Jordan Student")))));

        assertTrue(exception.getReason().contains("Row 3: Possible duplicate student"));
        verify(userRepository, never()).saveAndFlush(any());
        verify(userCredentialRepository, never()).save(any());
    }

    @Test
    void importCreatesStudentAccountsWithTemporaryPasswordAndAdmissionNumber() throws IOException {
        when(studentProfileRepository.existsByInstitution_IdAndStudent_DisplayNameIgnoreCaseAndDateOfBirth(
                institution.getId(), "Jordan Student", java.time.LocalDate.of(2011, 4, 12)))
                .thenReturn(false);
        when(studentGuardianRepository.findPhonesByInstitutionAndStudentName(
                institution.getId(), "Jordan Student"))
                .thenReturn(List.of());
        when(userRepository.existsByUsername(any())).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(passwordEncoder.encode(any(CharSequence.class))).thenReturn("encoded-temporary-password");
        StudentProfile importedProfile = new StudentProfile(
                institution, new User("existing.student", null, "Existing Student"),
                "NORTH-2026-ABC12345", null, null, null, null);
        when(studentProfileService.createImported(
                any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(importedProfile);

        var result = service.importStudents(institution.getId(), workbook(List.of(studentRow("Jordan Student"))));

        assertEquals(1, result.importedCount());
        assertEquals(1, result.students().size());
        assertEquals("NORTH-2026-ABC12345", result.students().get(0).admissionNumber());
        assertEquals(16, result.students().get(0).temporaryPassword().length());
        ArgumentCaptor<User> studentCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(studentCaptor.capture());
        assertTrue(studentCaptor.getValue().mustChangePassword());
        verify(userCredentialRepository).save(any());
        verify(institutionMembershipRepository).save(any());
        verify(classStudentMembershipRepository).save(any());
    }

    @Test
    void teacherWithoutActiveInstitutionMembershipCannotPreviewStudentImport() {
        when(organizationAuthorization.canManageInstitutionClasses(institution.getId())).thenReturn(false);
        User teacher = new User("teacher.one", null, "Teacher One");
        when(userRepository.findByUsername("teacher.one")).thenReturn(java.util.Optional.of(teacher));
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(
                institution.getId(), teacher.getId()))
                .thenReturn(java.util.Optional.empty());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "teacher.one", null, List.of(new SimpleGrantedAuthority("ROLE_TEACHER"))));
        try {
            assertThrows(AccessDeniedException.class, () -> service.preview(institution.getId(), null));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private MockMultipartFile workbook(List<List<String>> rows) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Students");
            Row header = sheet.createRow(0);
            List<String> headers = List.of(
                    "Student Name", "Class Code", "Division Code", "Date of Birth",
                    "Guardian Name", "Guardian Relationship", "Guardian Phone", "Email", "General Register Number");
            for (int index = 0; index < headers.size(); index++) {
                header.createCell(index).setCellValue(headers.get(index));
            }
            for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
                Row row = sheet.createRow(rowIndex + 1);
                List<String> cells = rows.get(rowIndex);
                for (int columnIndex = 0; columnIndex < cells.size(); columnIndex++) {
                    row.createCell(columnIndex).setCellValue(cells.get(columnIndex));
                }
            }
            workbook.write(output);
            return new MockMultipartFile(
                    "file",
                    "students.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    output.toByteArray());
        }
    }

    private MockMultipartFile postmanWorkbook(String filename) throws IOException {
        Path path = Path.of("postman", "fixtures", filename);
        return new MockMultipartFile(
                "file",
                filename,
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                Files.readAllBytes(path));
    }

    private List<String> studentRow(String name) {
        return studentRow(name, "2011-04-12", "+911234567890");
    }

    private List<String> studentRow(String name, String dateOfBirth, String guardianPhone) {
        return studentRow(name, dateOfBirth, guardianPhone, null, null);
    }

    private List<String> studentRow(
            String name, String dateOfBirth, String guardianPhone, String email, String generalRegisterNumber) {
        return java.util.Arrays.asList(
                name, "G8", "A", dateOfBirth, "Parent Name", "Parent", guardianPhone, email, generalRegisterNumber);
    }
}
