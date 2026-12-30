package com.classpilot.organization.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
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
import com.classpilot.shared.identity.domain.model.ClassTeacherAssignment;
import com.classpilot.shared.identity.domain.model.InstitutionMembership;
import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassTeacherAssignmentRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.InstitutionMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import com.classpilot.shared.security.OrganizationAuthorization;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SchoolClassServiceTest {

    @Mock private SchoolClassRepository schoolClassRepository;
    @Mock private InstitutionRepository institutionRepository;
    @Mock private SchoolSectionRepository schoolSectionRepository;
    @Mock private UserRepository userRepository;
    @Mock private InstitutionMembershipRepository institutionMembershipRepository;
    @Mock private ClassTeacherAssignmentRepository classTeacherAssignmentRepository;
    @Mock private OrganizationAuthorization organizationAuthorization;

    private SchoolClassService service;

    @BeforeEach
    void setUp() {
        service = new SchoolClassService(
                schoolClassRepository,
                institutionRepository,
                schoolSectionRepository,
                userRepository,
                institutionMembershipRepository,
                classTeacherAssignmentRepository,
                organizationAuthorization);
    }

    @Test
    void reassigningTeacherReactivatesExistingClassAssignment() {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution institution = new Institution(
                organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        SchoolClass schoolClass = new SchoolClass(institution, "Grade 1", "GRADE-1");
        User teacher = new User("teacher.one", "teacher@example.test", "Teacher One");
        InstitutionMembership membership = new InstitutionMembership(institution, teacher, "TEACHER");
        ClassTeacherAssignment assignment = new ClassTeacherAssignment(schoolClass, teacher);
        assignment.revoke();

        when(schoolClassRepository.findByIdAndStatus(schoolClass.getId(), "ACTIVE"))
                .thenReturn(Optional.of(schoolClass));
        when(organizationAuthorization.canManageInstitutionClasses(institution.getId())).thenReturn(true);
        when(userRepository.findById(teacher.getId())).thenReturn(Optional.of(teacher));
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), teacher.getId()))
                .thenReturn(Optional.of(membership));
        when(classTeacherAssignmentRepository.findBySchoolClass_IdAndTeacher_Id(
                schoolClass.getId(), teacher.getId()))
                .thenReturn(Optional.of(assignment));

        service.assignTeacher(schoolClass.getId(), teacher.getId());

        assertEquals("ACTIVE", assignment.getStatus());
        verify(classTeacherAssignmentRepository).saveAndFlush(assignment);
    }

    @Test
    void assigningClassTeacherRequiresAnActiveDivisionAndStoresTheSubject() {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution institution = new Institution(
                organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        SchoolClass schoolClass = new SchoolClass(institution, "Grade 1", "GRADE-1");
        SchoolSection division = new SchoolSection(schoolClass, "Division A", "A");
        User teacher = new User("teacher.one", "teacher@example.test", "Teacher One");

        when(schoolClassRepository.findByIdAndStatus(schoolClass.getId(), "ACTIVE"))
                .thenReturn(Optional.of(schoolClass));
        when(organizationAuthorization.canManageInstitutionClasses(institution.getId())).thenReturn(true);
        when(userRepository.findById(teacher.getId())).thenReturn(Optional.of(teacher));
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), teacher.getId()))
                .thenReturn(Optional.of(new InstitutionMembership(institution, teacher, "TEACHER")));
        when(schoolSectionRepository.findByIdAndStatus("division-a", "ACTIVE")).thenReturn(Optional.of(division));
        when(classTeacherAssignmentRepository.findBySchoolClass_IdAndTeacher_Id(
                schoolClass.getId(), teacher.getId())).thenReturn(Optional.empty());
        when(classTeacherAssignmentRepository.findByTeacher_IdAndSchoolClass_Institution_IdAndStatus(
                teacher.getId(), institution.getId(), "ACTIVE")).thenReturn(List.of());

        service.assignTeacher(schoolClass.getId(), teacher.getId(), true, "division-a", " Mathematics ");

        ArgumentCaptor<ClassTeacherAssignment> assignment = ArgumentCaptor.forClass(ClassTeacherAssignment.class);
        verify(classTeacherAssignmentRepository).saveAndFlush(assignment.capture());
        assertTrue(assignment.getValue().isClassTeacher());
        assertEquals(division, assignment.getValue().getSection());
        assertEquals("Mathematics", assignment.getValue().getTeachingSubject());
    }

    @Test
    void classTeacherCannotBeAssignedToMultipleDivisionsInAnInstitution() {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution institution = new Institution(
                organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        SchoolClass selectedClass = new SchoolClass(institution, "Grade 1", "GRADE-1");
        SchoolClass otherClass = new SchoolClass(institution, "Grade 2", "GRADE-2");
        SchoolSection selectedDivision = new SchoolSection(selectedClass, "Division A", "A");
        User teacher = new User("teacher.one", "teacher@example.test", "Teacher One");
        ClassTeacherAssignment existingDesignation = new ClassTeacherAssignment(otherClass, teacher);
        existingDesignation.designateAsClassTeacher(
                new SchoolSection(otherClass, "Division B", "B"), "Science");

        when(schoolClassRepository.findByIdAndStatus(selectedClass.getId(), "ACTIVE"))
                .thenReturn(Optional.of(selectedClass));
        when(organizationAuthorization.canManageInstitutionClasses(institution.getId())).thenReturn(true);
        when(userRepository.findById(teacher.getId())).thenReturn(Optional.of(teacher));
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), teacher.getId()))
                .thenReturn(Optional.of(new InstitutionMembership(institution, teacher, "TEACHER")));
        when(schoolSectionRepository.findByIdAndStatus("division-a", "ACTIVE"))
                .thenReturn(Optional.of(selectedDivision));
        when(classTeacherAssignmentRepository.findBySchoolClass_IdAndTeacher_Id(
                selectedClass.getId(), teacher.getId())).thenReturn(Optional.empty());
        when(classTeacherAssignmentRepository.findByTeacher_IdAndSchoolClass_Institution_IdAndStatus(
                teacher.getId(), institution.getId(), "ACTIVE")).thenReturn(List.of(existingDesignation));

        var exception = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.assignTeacher(
                        selectedClass.getId(), teacher.getId(), true, "division-a", "Mathematics"));

        assertEquals(org.springframework.http.HttpStatus.CONFLICT, exception.getStatusCode());
        verify(classTeacherAssignmentRepository, org.mockito.Mockito.never()).saveAndFlush(any());
    }
}
