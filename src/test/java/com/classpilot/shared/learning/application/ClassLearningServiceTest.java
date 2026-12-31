package com.classpilot.shared.learning.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.classpilot.organization.domain.enums.InstitutionType;
import com.classpilot.organization.domain.model.Institution;
import com.classpilot.organization.domain.model.Organization;
import com.classpilot.organization.domain.model.SchoolClass;
import com.classpilot.organization.domain.model.SchoolSection;
import com.classpilot.organization.domain.repository.OrganizationRepository;
import com.classpilot.organization.domain.repository.SchoolClassRepository;
import com.classpilot.organization.domain.repository.SchoolSectionRepository;
import com.classpilot.shared.identity.domain.model.ClassTeacherAssignment;
import com.classpilot.shared.identity.domain.model.InstitutionMembership;
import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassStudentMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassTeacherAssignmentRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.InstitutionMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import com.classpilot.shared.learning.domain.AttendanceRecord;
import com.classpilot.shared.learning.domain.AttendanceStatus;
import com.classpilot.shared.learning.domain.AssessmentResult;
import com.classpilot.shared.learning.domain.ClassAssessment;
import com.classpilot.shared.learning.domain.StudentAchievement;
import com.classpilot.shared.learning.infrastructure.AssessmentResultRepository;
import com.classpilot.shared.learning.infrastructure.AttendanceRecordRepository;
import com.classpilot.shared.learning.infrastructure.ClassAssessmentRepository;
import com.classpilot.shared.learning.infrastructure.StudentAchievementRepository;
import com.classpilot.shared.security.OrganizationAuthorization;
import com.classpilot.student.infrastructure.StudentProfileRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class ClassLearningServiceTest {

    @Mock private SchoolClassRepository schoolClassRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private SchoolSectionRepository schoolSectionRepository;
    @Mock private ClassStudentMembershipRepository classStudentMembershipRepository;
    @Mock private ClassTeacherAssignmentRepository classTeacherAssignmentRepository;
    @Mock private InstitutionMembershipRepository institutionMembershipRepository;
    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private UserRepository userRepository;
    @Mock private AttendanceRecordRepository attendanceRecordRepository;
    @Mock private ClassAssessmentRepository classAssessmentRepository;
    @Mock private AssessmentResultRepository assessmentResultRepository;
    @Mock private StudentAchievementRepository studentAchievementRepository;
    @Mock private OrganizationAuthorization organizationAuthorization;

    private ClassLearningService service;
    private SchoolClass schoolClass;
    private Institution institution;
    private Organization organization;

    @BeforeEach
    void setUp() throws Exception {
        service = new ClassLearningService(
                schoolClassRepository,
                organizationRepository,
                schoolSectionRepository,
                classStudentMembershipRepository,
                classTeacherAssignmentRepository,
                institutionMembershipRepository,
                studentProfileRepository,
                userRepository,
                attendanceRecordRepository,
                classAssessmentRepository,
                assessmentResultRepository,
                studentAchievementRepository,
                organizationAuthorization);
        organization = new Organization("North Academy", "NORTH");
        institution = new Institution(organization, "North Campus", "NORTH", InstitutionType.SCHOOL);
        schoolClass = new SchoolClass(institution, "Grade 8", "G8");
        setField(schoolClass, "id", "class-1");
    }

    private void stubClassAccess() {
        when(schoolClassRepository.findByIdAndStatus("class-1", "ACTIVE"))
                .thenReturn(Optional.of(schoolClass));
        when(organizationAuthorization.canManageInstitutionClasses(institution.getId())).thenReturn(false);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void teacherCannotReadAnUnassignedClass() {
        stubClassAccess();
        User teacher = new User("teacher.one", "teacher@example.test", "Teacher One");
        setId(teacher, "teacher-1");
        authenticate("teacher.one", "ROLE_TEACHER");
        when(userRepository.findByUsername("teacher.one")).thenReturn(Optional.of(teacher));
        when(classTeacherAssignmentRepository.existsBySchoolClass_IdAndTeacher_IdAndStatus(
                        "class-1", "teacher-1", "ACTIVE"))
                .thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> service.roster("class-1"));
        verify(classStudentMembershipRepository, never()).findBySchoolClass_IdAndStatus("class-1", "ACTIVE");
    }

    @Test
    void assignedTeacherCanReadTheirClassDashboard() {
        stubClassAccess();
        User teacher = new User("teacher.one", "teacher@example.test", "Teacher One");
        setId(teacher, "teacher-1");
        authenticate("teacher.one", "ROLE_TEACHER");
        when(userRepository.findByUsername("teacher.one")).thenReturn(Optional.of(teacher));
        when(classTeacherAssignmentRepository.existsBySchoolClass_IdAndTeacher_IdAndStatus(
                        "class-1", "teacher-1", "ACTIVE"))
                .thenReturn(true);
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), "teacher-1"))
                .thenReturn(Optional.of(new InstitutionMembership(institution, teacher, "TEACHER")));

        var dashboard = service.dashboard("class-1");

        assertEquals("class-1", dashboard.classId());
        assertEquals("Grade 8", dashboard.className());
    }

    @Test
    void teacherAssignedAsClassTeacherSeesTheirDesignatedDivisionAndSubject() throws Exception {
        User teacher = new User("teacher.one", "teacher@example.test", "Teacher One");
        setId(teacher, "teacher-1");
        authenticate("teacher.one", "ROLE_TEACHER");
        SchoolSection division = new SchoolSection(schoolClass, "Division A", "A");
        ClassTeacherAssignment assignment = new ClassTeacherAssignment(schoolClass, teacher);
        assignment.designateAsClassTeacher(division, "Mathematics");
        when(userRepository.findByUsername("teacher.one")).thenReturn(Optional.of(teacher));
        when(classTeacherAssignmentRepository.findByTeacher_IdAndStatus("teacher-1", "ACTIVE"))
                .thenReturn(List.of(assignment));
        when(classTeacherAssignmentRepository.existsBySchoolClass_IdAndTeacher_IdAndStatus(
                        "class-1", "teacher-1", "ACTIVE"))
                .thenReturn(true);
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), "teacher-1"))
                .thenReturn(Optional.of(new InstitutionMembership(institution, teacher, "TEACHER")));

        var classes = service.listAssignedClasses();

        assertEquals(1, classes.size());
        assertTrue(classes.get(0).classTeacher());
        assertEquals("Division A", classes.get(0).divisionName());
        assertEquals("Mathematics", classes.get(0).teachingSubject());
    }

    @Test
    void organizationAdministratorCannotReadAClassOutsideTheirOrganizationScope() {
        stubClassAccess();
        authenticate("org.admin", "ROLE_USER", "ROLE_ADMIN");
        when(userRepository.findByUsername("org.admin")).thenReturn(Optional.of(
                new User("org.admin", "admin@example.test", "Organization Admin")));

        assertThrows(AccessDeniedException.class, () -> service.dashboard("class-1"));
        verify(attendanceRecordRepository, never())
                .findBySchoolClass_IdAndAttendanceDateOrderByStudent_DisplayName(
                        org.mockito.ArgumentMatchers.eq("class-1"),
                        org.mockito.ArgumentMatchers.any());
    }

    @Test
    void organizationAdministratorCanListClassesWithinTheirOrganization() {
        when(organizationAuthorization.canManage("org-1")).thenReturn(true);
        when(organizationRepository.findById("org-1")).thenReturn(Optional.of(organization));
        when(schoolClassRepository.findByInstitution_Organization_IdAndStatusOrderByName("org-1", "ACTIVE"))
                .thenReturn(List.of(schoolClass));

        var classes = service.listOrganizationClasses("org-1");

        assertEquals(1, classes.size());
        assertEquals("class-1", classes.get(0).classId());
        assertEquals("Grade 8", classes.get(0).className());
    }

    @Test
    void institutionAdministratorCanListOnlyTheirInstitutionClasses() {
        when(organizationAuthorization.canManageInstitutionClasses(institution.getId())).thenReturn(true);
        when(schoolClassRepository.findByInstitution_IdAndStatusOrderByName(institution.getId(), "ACTIVE"))
                .thenReturn(List.of(schoolClass));

        var classes = service.listInstitutionClasses(institution.getId());

        assertEquals(1, classes.size());
        assertEquals("class-1", classes.get(0).classId());
        assertEquals(institution.getId(), classes.get(0).institutionId());
    }

    @Test
    void institutionAdministratorCannotListClassesOutsideTheirInstitutionScope() {
        when(organizationAuthorization.canManageInstitutionClasses(institution.getId())).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> service.listInstitutionClasses(institution.getId()));
        verify(schoolClassRepository, never())
                .findByInstitution_IdAndStatusOrderByName(institution.getId(), "ACTIVE");
    }

    @Test
    void studentLearningQueriesUseOnlyTheAuthenticatedStudentId() {
        User student = new User("student.one", "student@example.test", "Student One");
        setId(student, "student-1");
        authenticate("student.one", "ROLE_STUDENT");
        when(userRepository.findByUsername("student.one")).thenReturn(Optional.of(student));

        service.myLearning();

        verify(attendanceRecordRepository).findByStudent_IdOrderByAttendanceDateDesc("student-1");
        verify(assessmentResultRepository).findByStudent_IdOrderByAssessment_AssessmentDateDesc("student-1");
        verify(studentAchievementRepository).findByStudent_IdOrderByAchievementDateDesc("student-1");
        verify(attendanceRecordRepository, never()).findByStudent_IdOrderByAttendanceDateDesc("student-2");
    }

    @Test
    void studentLearningIncludesMultipleActiveInstitutionsAndScopesRecordsToThem() {
        User student = new User("student.one", "student@example.test", "Student One");
        setId(student, "student-1");
        authenticate("student.one", "ROLE_STUDENT");
        when(userRepository.findByUsername("student.one")).thenReturn(Optional.of(student));

        Organization otherOrganization = new Organization("West Academy", "WEST");
        Institution otherInstitution = new Institution(
                otherOrganization, "West Coaching", "WEST-COACHING", InstitutionType.COACHING);
        SchoolClass otherClass = new SchoolClass(otherInstitution, "Level 2", "L2");
        Organization unrelatedOrganization = new Organization("Central Academy", "CENTRAL");
        Institution unrelatedInstitution = new Institution(
                unrelatedOrganization, "Central School", "CENTRAL-SCHOOL", InstitutionType.SCHOOL);
        SchoolClass unrelatedClass = new SchoolClass(unrelatedInstitution, "Grade 3", "G3");
        ClassAssessment activeAssessment = new ClassAssessment(
                schoolClass, null, student, "Science", null,
                java.time.LocalDate.parse("2026-03-01"), BigDecimal.valueOf(20));
        ClassAssessment unrelatedAssessment = new ClassAssessment(
                unrelatedClass, null, student, "History", null,
                java.time.LocalDate.parse("2026-03-01"), BigDecimal.valueOf(20));

        when(institutionMembershipRepository.findByUser_IdAndStatusAndRoleOrderByInstitution_Name(
                        "student-1", "ACTIVE", "STUDENT"))
                .thenReturn(List.of(
                        new InstitutionMembership(institution, student, "STUDENT"),
                        new InstitutionMembership(otherInstitution, student, "STUDENT")));
        when(attendanceRecordRepository.findByStudent_IdOrderByAttendanceDateDesc("student-1"))
                .thenReturn(List.of(
                        new AttendanceRecord(
                                schoolClass, null, student, student,
                                java.time.LocalDate.parse("2026-03-01"), AttendanceStatus.PRESENT, null),
                        new AttendanceRecord(
                                otherClass, null, student, student,
                                java.time.LocalDate.parse("2026-03-02"), AttendanceStatus.LATE, null),
                        new AttendanceRecord(
                                unrelatedClass, null, student, student,
                                java.time.LocalDate.parse("2026-03-03"), AttendanceStatus.ABSENT, null)));
        when(assessmentResultRepository.findByStudent_IdOrderByAssessment_AssessmentDateDesc("student-1"))
                .thenReturn(List.of(
                        new AssessmentResult(activeAssessment, student, student, BigDecimal.valueOf(18), null),
                        new AssessmentResult(unrelatedAssessment, student, student, BigDecimal.valueOf(16), null)));
        when(studentAchievementRepository.findByStudent_IdOrderByAchievementDateDesc("student-1"))
                .thenReturn(List.of(
                        new StudentAchievement(
                                schoolClass, student, student, "Science award", "Academic", null,
                                java.time.LocalDate.parse("2026-03-04")),
                        new StudentAchievement(
                                unrelatedClass, student, student, "History award", "Academic", null,
                                java.time.LocalDate.parse("2026-03-04"))));

        var learning = service.myLearning();

        assertEquals(2, learning.institutions().size());
        assertEquals(2, learning.attendance().size());
        assertEquals(1, learning.results().size());
        assertEquals(1, learning.achievements().size());
        assertTrue(learning.institutions().stream()
                .anyMatch(item -> item.institutionName().equals("West Coaching")
                        && item.organizationName().equals("West Academy")
                        && item.institutionType().equals("COACHING")));
        assertTrue(learning.attendance().stream()
                .allMatch(entry -> entry.institutionId().equals(institution.getId())
                        || entry.institutionId().equals(otherInstitution.getId())));
    }

    private void authenticate(String username, String... roles) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                username,
                "password",
                List.of(roles).stream().map(SimpleGrantedAuthority::new).toList()));
    }

    private void setId(User user, String id) {
        try {
            setField(user, "id", id);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private void setField(Object target, String fieldName, Object value) throws Exception {
        var field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }
}
