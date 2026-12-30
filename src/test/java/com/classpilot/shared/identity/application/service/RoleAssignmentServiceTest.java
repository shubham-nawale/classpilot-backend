package com.classpilot.shared.identity.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.classpilot.organization.domain.enums.InstitutionType;
import com.classpilot.organization.domain.model.Institution;
import com.classpilot.organization.domain.model.Organization;
import com.classpilot.organization.domain.model.SchoolClass;
import com.classpilot.organization.domain.model.SchoolSection;
import com.classpilot.organization.domain.repository.InstitutionRepository;
import com.classpilot.organization.domain.repository.OrganizationRepository;
import com.classpilot.shared.identity.domain.model.ClassTeacherAssignment;
import com.classpilot.shared.identity.domain.model.ClassStudentMembership;
import com.classpilot.shared.identity.domain.model.InstitutionMembership;
import com.classpilot.shared.identity.domain.model.OrganizationMembership;
import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassStudentMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassTeacherAssignmentRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.InstitutionMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.OrganizationMembershipRepository;
import com.classpilot.shared.security.OrganizationAuthorization;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class RoleAssignmentServiceTest {

    @Mock private OrganizationMembershipRepository organizationMembershipRepository;
    @Mock private InstitutionMembershipRepository institutionMembershipRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private InstitutionRepository institutionRepository;
    @Mock private ClassStudentMembershipRepository classStudentMembershipRepository;
    @Mock private ClassTeacherAssignmentRepository classTeacherAssignmentRepository;
    @Mock private OrganizationAuthorization organizationAuthorization;

    private RoleAssignmentService service;

    @BeforeEach
    void setUp() {
        service = new RoleAssignmentService(
                organizationMembershipRepository,
                institutionMembershipRepository,
                organizationRepository,
                institutionRepository,
                classStudentMembershipRepository,
                classTeacherAssignmentRepository,
                organizationAuthorization);
    }

    @Test
    void organizationAdminCanListOrganizationAndInstitutionRolesInTheirOrganization() {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution institution = new Institution(
                organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        User organizationUser = new User("member.one", "member@example.test", "Member One");
        User institutionUser = new User("teacher.one", "teacher@example.test", "Teacher One");
        when(organizationAuthorization.canManage(organization.getId())).thenReturn(true);
        when(organizationRepository.findById(organization.getId())).thenReturn(Optional.of(organization));
        when(organizationMembershipRepository.findByOrganizationIdAndStatus(organization.getId(), "ACTIVE"))
                .thenReturn(List.of(new OrganizationMembership(organization, organizationUser, "MEMBER")));
        when(institutionRepository.findByOrganizationIdAndStatusOrderByName(
                organization.getId(), com.classpilot.organization.domain.enums.InstitutionStatus.ACTIVE))
                .thenReturn(List.of(institution));
        when(institutionMembershipRepository.findByInstitutionIdAndStatus(institution.getId(), "ACTIVE"))
                .thenReturn(List.of(new InstitutionMembership(institution, institutionUser, "TEACHER")));

        var assignments = service.listOrganizationAssignments(
                authentication("org.admin", "ROLE_ADMIN"),
                organization.getId());

        assertEquals(2, assignments.size());
        assertEquals(List.of("ORGANIZATION", "INSTITUTION"),
                assignments.stream().map(RoleAssignmentService.RoleAssignment::scopeType).toList());
        assertEquals(List.of("MEMBER", "TEACHER"),
                assignments.stream().map(RoleAssignmentService.RoleAssignment::role).toList());
    }

    @Test
    void organizationAdminCanChangeMemberRoleInTheirOrganization() throws Exception {
        Organization organization = new Organization("North Academy", "NORTH");
        User target = new User("member.one", "member@example.test", "Member One");
        OrganizationMembership membership = new OrganizationMembership(organization, target, "MEMBER");
        setField(membership, "version", 4L);
        when(organizationAuthorization.canManage(organization.getId())).thenReturn(true);
        when(organizationMembershipRepository.findByOrganizationIdAndUserId(organization.getId(), target.getId()))
                .thenReturn(Optional.of(membership));
        when(organizationMembershipRepository.saveAndFlush(membership)).thenReturn(membership);

        var result = service.updateOrganizationRole(
                authentication("org.admin", "ROLE_ADMIN"),
                organization.getId(),
                target.getId(),
                new RoleAssignmentService.UpdateRole("ORGANIZATION_ADMIN", 4L));

        assertEquals("ORGANIZATION_ADMIN", result.role());
        verify(organizationMembershipRepository).saveAndFlush(membership);
    }

    @Test
    void organizationAdminCannotChangeAnOrganizationOwnerRole() throws Exception {
        Organization organization = new Organization("North Academy", "NORTH");
        User target = new User("owner.one", "owner@example.test", "Owner One");
        OrganizationMembership membership = new OrganizationMembership(organization, target, "ORGANIZATION_OWNER");
        setField(membership, "version", 1L);
        when(organizationAuthorization.canManage(organization.getId())).thenReturn(true);
        when(organizationMembershipRepository.findByOrganizationIdAndUserId(organization.getId(), target.getId()))
                .thenReturn(Optional.of(membership));

        assertThrows(AccessDeniedException.class, () -> service.updateOrganizationRole(
                authentication("org.admin", "ROLE_ADMIN"),
                organization.getId(),
                target.getId(),
                new RoleAssignmentService.UpdateRole("MEMBER", 1L)));
    }

    @Test
    void institutionAdminCanChangeRolesOnlyInTheirInstitutionAndCannotGrantInstitutionAdmin() throws Exception {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution institution = new Institution(
                organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        User target = new User("teacher.one", "teacher@example.test", "Teacher One");
        InstitutionMembership membership = new InstitutionMembership(institution, target, "TEACHER");
        setField(membership, "version", 2L);
        when(organizationAuthorization.canManageInstitutionClasses(institution.getId())).thenReturn(true);
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), target.getId()))
                .thenReturn(Optional.of(membership));
        when(organizationAuthorization.canManage(organization.getId())).thenReturn(false);
        when(institutionMembershipRepository.saveAndFlush(membership)).thenReturn(membership);

        var updated = service.updateInstitutionRole(
                authentication("institution.admin", "ROLE_INSTITUTION_ADMIN"),
                institution.getId(),
                target.getId(),
                new RoleAssignmentService.UpdateRole("STUDENT", 2L));

        assertEquals("STUDENT", updated.role());

        assertThrows(ResponseStatusException.class, () -> service.updateInstitutionRole(
                authentication("institution.admin", "ROLE_INSTITUTION_ADMIN"),
                institution.getId(),
                target.getId(),
                new RoleAssignmentService.UpdateRole("INSTITUTION_ADMIN", 2L)));
    }

    @Test
    void changingTeacherRoleRevokesClassTeacherAssignments() throws Exception {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution institution = new Institution(
                organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        User target = new User("teacher.one", "teacher@example.test", "Teacher One");
        InstitutionMembership membership = new InstitutionMembership(institution, target, "TEACHER");
        setField(membership, "version", 2L);
        SchoolClass schoolClass = new SchoolClass(institution, "Grade 1", "GRADE-1");
        ClassTeacherAssignment assignment = new ClassTeacherAssignment(schoolClass, target);
        assignment.designateAsClassTeacher(new SchoolSection(schoolClass, "Division A", "A"), "Mathematics");
        when(organizationAuthorization.canManageInstitutionClasses(institution.getId())).thenReturn(true);
        when(organizationAuthorization.canManage(organization.getId())).thenReturn(false);
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), target.getId()))
                .thenReturn(Optional.of(membership));
        when(classTeacherAssignmentRepository.findByTeacher_IdAndSchoolClass_Institution_IdAndStatus(
                target.getId(), institution.getId(), "ACTIVE"))
                .thenReturn(List.of(assignment));
        when(institutionMembershipRepository.saveAndFlush(membership)).thenReturn(membership);

        service.updateInstitutionRole(
                authentication("institution.admin", "ROLE_INSTITUTION_ADMIN"),
                institution.getId(),
                target.getId(),
                new RoleAssignmentService.UpdateRole("STUDENT", 2L));

        assertEquals("INACTIVE", assignment.getStatus());
        assertFalse(assignment.isClassTeacher());
        assertNull(assignment.getSection());
        assertNull(assignment.getTeachingSubject());
        verify(classTeacherAssignmentRepository).saveAll(List.of(assignment));
    }

    @Test
    void revokingStudentRoleRemovesClassMemberships() throws Exception {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution institution = new Institution(
                organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        User target = new User("student.one", "student@example.test", "Student One");
        InstitutionMembership membership = new InstitutionMembership(institution, target, "STUDENT");
        setField(membership, "version", 3L);
        ClassStudentMembership classMembership = new ClassStudentMembership(
                new SchoolClass(institution, "Grade 1", "GRADE-1"), target);
        when(organizationAuthorization.canManageInstitutionClasses(institution.getId())).thenReturn(true);
        when(organizationAuthorization.canManage(organization.getId())).thenReturn(false);
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), target.getId()))
                .thenReturn(Optional.of(membership));
        when(classStudentMembershipRepository.findByStudent_IdAndSchoolClass_Institution_IdAndStatus(
                target.getId(), institution.getId(), "ACTIVE"))
                .thenReturn(List.of(classMembership));
        when(institutionMembershipRepository.saveAndFlush(membership)).thenReturn(membership);

        service.revokeInstitutionRole(
                authentication("institution.admin", "ROLE_INSTITUTION_ADMIN"),
                institution.getId(),
                target.getId(),
                3L);

        assertEquals("INACTIVE", classMembership.getStatus());
        verify(classStudentMembershipRepository).saveAll(List.of(classMembership));
    }

    @Test
    void staleRoleAssignmentVersionIsRejected() throws Exception {
        Organization organization = new Organization("North Academy", "NORTH");
        User target = new User("member.one", "member@example.test", "Member One");
        OrganizationMembership membership = new OrganizationMembership(organization, target, "MEMBER");
        setField(membership, "version", 4L);
        when(organizationAuthorization.canManage(organization.getId())).thenReturn(true);
        when(organizationMembershipRepository.findByOrganizationIdAndUserId(organization.getId(), target.getId()))
                .thenReturn(Optional.of(membership));

        assertThrows(ResponseStatusException.class, () -> service.revokeOrganizationRole(
                authentication("org.admin", "ROLE_ADMIN"),
                organization.getId(),
                target.getId(),
                3L));
    }

    private static UsernamePasswordAuthenticationToken authentication(String username, String... authorities) {
        return UsernamePasswordAuthenticationToken.authenticated(
                username,
                null,
                java.util.Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList());
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
