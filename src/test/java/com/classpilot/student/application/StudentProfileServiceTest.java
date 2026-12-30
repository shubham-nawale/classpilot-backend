package com.classpilot.student.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.classpilot.organization.domain.enums.InstitutionType;
import com.classpilot.organization.domain.model.Institution;
import com.classpilot.organization.domain.model.Organization;
import com.classpilot.organization.domain.model.SchoolClass;
import com.classpilot.organization.domain.model.SchoolSection;
import com.classpilot.organization.domain.repository.InstitutionRepository;
import com.classpilot.organization.domain.repository.SchoolClassRepository;
import com.classpilot.organization.domain.repository.SchoolSectionRepository;
import com.classpilot.shared.identity.domain.model.ClassStudentMembership;
import com.classpilot.shared.identity.domain.model.ClassTeacherAssignment;
import com.classpilot.shared.identity.domain.model.InstitutionMembership;
import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassStudentMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassTeacherAssignmentRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.InstitutionMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import com.classpilot.shared.security.OrganizationAuthorization;
import com.classpilot.student.domain.model.StudentProfile;
import com.classpilot.student.infrastructure.StudentAddressRepository;
import com.classpilot.student.infrastructure.StudentGuardianRepository;
import com.classpilot.student.infrastructure.StudentProfileRepository;
import java.lang.reflect.Field;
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
class StudentProfileServiceTest {

    @Mock private StudentProfileRepository profileRepository;
    @Mock private StudentGuardianRepository guardianRepository;
    @Mock private StudentAddressRepository addressRepository;
    @Mock private ClassStudentMembershipRepository classStudentMembershipRepository;
    @Mock private ClassTeacherAssignmentRepository classTeacherAssignmentRepository;
    @Mock private InstitutionRepository institutionRepository;
    @Mock private SchoolClassRepository schoolClassRepository;
    @Mock private SchoolSectionRepository schoolSectionRepository;
    @Mock private OrganizationAuthorization organizationAuthorization;
    @Mock private InstitutionMembershipRepository institutionMembershipRepository;
    @Mock private UserRepository userRepository;

    private StudentProfileService service;
    private Institution institution;
    private StudentProfile profile;
    private ClassStudentMembership activePlacement;

    @BeforeEach
    void setUp() throws Exception {
        service = new StudentProfileService(
                profileRepository,
                guardianRepository,
                addressRepository,
                classStudentMembershipRepository,
                classTeacherAssignmentRepository,
                institutionRepository,
                schoolClassRepository,
                schoolSectionRepository,
                organizationAuthorization,
                institutionMembershipRepository,
                userRepository);
        Organization organization = new Organization("North Academy", "NORTH");
        institution = new Institution(organization, "North Campus", "NORTH", InstitutionType.SCHOOL);
        SchoolClass schoolClass = new SchoolClass(institution, "Grade 8", "G8");
        SchoolSection section = new SchoolSection(schoolClass, "Division A", "A");
        User student = new User("student.one", "student@example.test", "Student One");
        setField(student, "id", "student-1");
        profile = new StudentProfile(institution, student, "NORTH-2026-001", null, null, null, null);
        setField(profile, "id", "profile-1");
        setField(profile, "version", 1L);
        activePlacement = new ClassStudentMembership(schoolClass, section, student);

        lenient().when(organizationAuthorization.canManageInstitutionClasses(institution.getId())).thenReturn(true);
        lenient().when(institutionRepository.findById(institution.getId())).thenReturn(Optional.of(institution));
        lenient().when(profileRepository.findByIdAndInstitution_Id(profile.getId(), institution.getId()))
                .thenReturn(Optional.of(profile));
        lenient().when(profileRepository.saveAndFlush(profile)).thenReturn(profile);
        lenient().when(institutionMembershipRepository
                        .findByInstitutionIdAndStatusAndRoleOrderByUser_DisplayName(
                                institution.getId(), "ACTIVE", "STUDENT"))
                .thenReturn(List.of(new InstitutionMembership(institution, profile.getStudent(), "STUDENT")));
        lenient().when(classStudentMembershipRepository.findByStudent_IdAndSchoolClass_Institution_IdAndStatus(
                student.getId(), institution.getId(), "ACTIVE"))
                .thenReturn(List.of(activePlacement))
                .thenReturn(List.of());
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void clearingClassAndDivisionRemovesTheActivePlacement() {
        service.update(
                institution.getId(),
                profile.getId(),
                new StudentProfileService.UpdateStudent(
                        1L, null, null, null, null, null, null,
                        List.of(new StudentProfileService.GuardianInput(
                                "Parent One", "Parent", "+911234567890", null, true)),
                        List.of()));

        assertEquals("INACTIVE", activePlacement.getStatus());
        verify(classStudentMembershipRepository).saveAll(List.of(activePlacement));
    }

    @Test
    void changingPlacementReassignsTheExistingActiveMembership() throws Exception {
        SchoolClass nextClass = new SchoolClass(institution, "Grade 9", "G9");
        SchoolSection nextSection = new SchoolSection(nextClass, "Division B", "B");
        setField(nextSection, "id", "section-b");
        when(schoolClassRepository.findByIdAndStatus(nextClass.getId(), "ACTIVE"))
                .thenReturn(Optional.of(nextClass));
        when(schoolSectionRepository.findByIdAndStatus(nextSection.getId(), "ACTIVE"))
                .thenReturn(Optional.of(nextSection));
        when(classStudentMembershipRepository.findByStudent_IdAndSchoolClass_Institution_IdAndStatus(
                profile.getStudent().getId(), institution.getId(), "ACTIVE"))
                .thenReturn(List.of(activePlacement), List.of(activePlacement));

        var result = service.update(
                institution.getId(),
                profile.getId(),
                new StudentProfileService.UpdateStudent(
                        1L, null, null, null, null, nextClass.getId(), nextSection.getId(),
                        List.of(new StudentProfileService.GuardianInput(
                                "Parent One", "Parent", "+911234567890", null, true)),
                        List.of()));

        assertEquals(nextClass, activePlacement.getSchoolClass());
        assertEquals(nextSection, activePlacement.getSection());
        assertEquals(1, result.classPlacements().size());
        assertEquals(nextSection.getName(), result.classPlacements().get(0).sectionName());
        verify(classStudentMembershipRepository).save(activePlacement);
    }

    @Test
    void studentProfileListRequiresInstitutionManagementPermission() {
        when(organizationAuthorization.canManageInstitutionClasses(institution.getId())).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> service.list(institution.getId()));
        verify(profileRepository, never()).findByInstitution_IdOrderByStudent_DisplayName(institution.getId());
    }

    @Test
    void teacherCanViewOnlyTheBasicRosterForAnAssignedClass() throws Exception {
        User teacher = new User("teacher.one", "teacher@example.test", "Teacher One");
        setField(teacher, "id", "teacher-1");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "teacher.one", "password", List.of(new SimpleGrantedAuthority("ROLE_TEACHER"))));
        when(organizationAuthorization.canManageInstitutionClasses(institution.getId())).thenReturn(false);
        when(userRepository.findByUsername("teacher.one")).thenReturn(Optional.of(teacher));
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), "teacher-1"))
                .thenReturn(Optional.of(new InstitutionMembership(institution, teacher, "TEACHER")));
        when(classTeacherAssignmentRepository.findByTeacher_IdAndSchoolClass_Institution_IdAndStatus(
                "teacher-1", institution.getId(), "ACTIVE"))
                .thenReturn(List.of(new ClassTeacherAssignment(activePlacement.getSchoolClass(), teacher)));
        when(classStudentMembershipRepository.findBySchoolClass_IdAndStatus(
                activePlacement.getSchoolClass().getId(), "ACTIVE"))
                .thenReturn(List.of(activePlacement));
        when(institutionMembershipRepository
                        .findByInstitutionIdAndStatusAndRoleOrderByUser_DisplayName(
                                institution.getId(), "ACTIVE", "STUDENT"))
                .thenReturn(List.of(new InstitutionMembership(institution, profile.getStudent(), "STUDENT")));
        when(profileRepository.findByInstitution_IdOrderByStudent_DisplayName(institution.getId()))
                .thenReturn(List.of(profile));

        var roster = service.listRoster(institution.getId());

        assertEquals(1, roster.size());
        assertEquals("student-1", roster.get(0).studentId());
        assertEquals("profile-1", roster.get(0).profileId());
        assertEquals("Student One", roster.get(0).name());
        assertEquals("NORTH-2026-001", roster.get(0).admissionNumber());
        assertEquals(1, roster.get(0).classPlacements().size());
        verify(guardianRepository, never()).findByStudentProfile_IdOrderByPrimaryContactDescName(profile.getId());
        verify(addressRepository, never()).findByStudentProfile_IdOrderByPrimaryAddressDescAddressType(profile.getId());
    }

    @Test
    void teacherWithoutActiveInstitutionMembershipCannotViewRoster() throws Exception {
        User teacher = new User("teacher.one", "teacher@example.test", "Teacher One");
        setField(teacher, "id", "teacher-1");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "teacher.one", "password", List.of(new SimpleGrantedAuthority("ROLE_TEACHER"))));
        when(organizationAuthorization.canManageInstitutionClasses(institution.getId())).thenReturn(false);
        when(userRepository.findByUsername("teacher.one")).thenReturn(Optional.of(teacher));
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), "teacher-1"))
                .thenReturn(Optional.of(new InstitutionMembership(institution, teacher, "STUDENT")));

        assertThrows(AccessDeniedException.class, () -> service.listRoster(institution.getId()));
        verify(profileRepository, never()).findByInstitution_IdOrderByStudent_DisplayName(institution.getId());
    }

    @Test
    void rosterIncludesActiveStudentMembershipsWithoutProfiles() throws Exception {
        User teacher = new User("teacher.one", "teacher@example.test", "Teacher One");
        setField(teacher, "id", "teacher-1");
        User existingStudent = new User("student.two", "student.two@example.test", "Existing Student");
        setField(existingStudent, "id", "student-2");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "teacher.one", "password", List.of(new SimpleGrantedAuthority("ROLE_TEACHER"))));
        when(organizationAuthorization.canManageInstitutionClasses(institution.getId())).thenReturn(false);
        when(userRepository.findByUsername("teacher.one")).thenReturn(Optional.of(teacher));
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), "teacher-1"))
                .thenReturn(Optional.of(new InstitutionMembership(institution, teacher, "TEACHER")));
        when(classTeacherAssignmentRepository.findByTeacher_IdAndSchoolClass_Institution_IdAndStatus(
                "teacher-1", institution.getId(), "ACTIVE"))
                .thenReturn(List.of(new ClassTeacherAssignment(activePlacement.getSchoolClass(), teacher)));
        when(institutionMembershipRepository
                        .findByInstitutionIdAndStatusAndRoleOrderByUser_DisplayName(
                                institution.getId(), "ACTIVE", "STUDENT"))
                .thenReturn(List.of(new InstitutionMembership(institution, existingStudent, "STUDENT")));
        when(profileRepository.findByInstitution_IdOrderByStudent_DisplayName(institution.getId()))
                .thenReturn(List.of());
        ClassStudentMembership classMembership = new ClassStudentMembership(
                activePlacement.getSchoolClass(), existingStudent);
        when(classStudentMembershipRepository.findBySchoolClass_IdAndStatus(
                activePlacement.getSchoolClass().getId(), "ACTIVE"))
                .thenReturn(List.of(classMembership));
        when(classStudentMembershipRepository.findByStudent_IdAndSchoolClass_Institution_IdAndStatus(
                "student-2", institution.getId(), "ACTIVE"))
                .thenReturn(List.of(classMembership));

        var roster = service.listRoster(institution.getId());

        assertEquals(1, roster.size());
        assertEquals("student-2", roster.get(0).studentId());
        assertNull(roster.get(0).profileId());
        assertEquals("Existing Student", roster.get(0).name());
        assertNull(roster.get(0).admissionNumber());
    }

    private void setField(Object target, String fieldName, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }
}
