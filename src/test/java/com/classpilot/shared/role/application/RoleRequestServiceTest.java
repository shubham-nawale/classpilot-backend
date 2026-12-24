package com.classpilot.shared.role.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.classpilot.organization.domain.model.Institution;
import com.classpilot.organization.domain.model.Organization;
import com.classpilot.organization.domain.model.SchoolClass;
import com.classpilot.organization.domain.enums.InstitutionStatus;
import com.classpilot.organization.domain.enums.InstitutionType;
import com.classpilot.organization.domain.repository.InstitutionRepository;
import com.classpilot.organization.domain.repository.OrganizationRepository;
import com.classpilot.organization.domain.repository.SchoolClassRepository;
import com.classpilot.shared.identity.domain.model.ClassStudentMembership;
import com.classpilot.shared.identity.domain.model.InstitutionMembership;
import com.classpilot.shared.identity.domain.model.OrganizationMembership;
import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassStudentMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.InstitutionMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.OrganizationMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import com.classpilot.shared.role.domain.RoleRequest;
import com.classpilot.shared.role.domain.RoleRequestRole;
import com.classpilot.shared.role.domain.RoleRequestStatus;
import com.classpilot.shared.role.infrastructure.RoleRequestMessageRepository;
import com.classpilot.shared.role.infrastructure.RoleRequestRepository;
import com.classpilot.shared.tenant.TenantContext;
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
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class RoleRequestServiceTest {

    @Mock private RoleRequestRepository requestRepository;
    @Mock private RoleRequestMessageRepository messageRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private InstitutionRepository institutionRepository;
    @Mock private SchoolClassRepository schoolClassRepository;
    @Mock private UserRepository userRepository;
    @Mock private OrganizationMembershipRepository organizationMembershipRepository;
    @Mock private InstitutionMembershipRepository institutionMembershipRepository;
    @Mock private ClassStudentMembershipRepository classStudentMembershipRepository;

    private RoleRequestService service;

    @BeforeEach
    void setUp() {
        service = new RoleRequestService(
                requestRepository, messageRepository, organizationRepository, institutionRepository,
                schoolClassRepository, userRepository, organizationMembershipRepository,
                institutionMembershipRepository, classStudentMembershipRepository);
    }

    @Test
    void mineReturnsEmptyWhenAuthenticatedUserHasNoPersistedRecord() {
        when(userRepository.findByUsername("bootstrap-admin")).thenReturn(Optional.empty());

        assertEquals(List.of(), service.mine(authentication("bootstrap-admin", "ROLE_SUPER_ADMIN")));
    }

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    @Test
    void institutionAdminApprovalCreatesTeacherMembership() throws Exception {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution institution = new Institution(organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        User requester = new User("new.teacher", "teacher@example.test", "New Teacher");
        User admin = new User("org.admin", "admin@example.test", "Org Admin");
        RoleRequest request = new RoleRequest(requester, organization, institution, null, RoleRequestRole.TEACHER);
        setField(request, "id", "request-1");
        setField(request, "version", 4L);

        when(requestRepository.findById("request-1")).thenReturn(Optional.of(request));
        when(userRepository.findByUsername("org.admin")).thenReturn(Optional.of(admin));
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), admin.getId()))
                .thenReturn(Optional.of(new InstitutionMembership(institution, admin, "INSTITUTION_ADMIN")));
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), requester.getId()))
                .thenReturn(Optional.empty());
        when(messageRepository.findByRoleRequestIdOrderByCreatedAtAsc("request-1")).thenReturn(List.of());
        setTenant(organization.getId());

        var result = service.review(
                authentication("org.admin", "ROLE_USER", "ROLE_INSTITUTION_ADMIN"),
                "request-1",
                new RoleRequestService.ReviewRequest("APPROVE", "Verified employment", 4L));

        assertEquals("APPROVED", result.status());
        assertEquals("TEACHER", result.requestedRole());
        verify(institutionMembershipRepository).save(any(InstitutionMembership.class));
        assertEquals(RoleRequestStatus.APPROVED, request.getStatus());
    }

    @Test
    void institutionAdminCanReviewStudentRequestForTheirInstitution() {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution institution = new Institution(organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        SchoolClass schoolClass = new SchoolClass(institution, "Grade 8A", "G8A");
        User requester = new User("student.one", "student@example.test", "Student One");
        User admin = new User("institution.admin", "institution.admin@example.test", "Institution Admin");
        RoleRequest request = new RoleRequest(
                requester, organization, institution, schoolClass, RoleRequestRole.STUDENT);
        setTenant(organization.getId());
        when(userRepository.findByUsername("institution.admin")).thenReturn(Optional.of(admin));
        when(requestRepository.findByOrganizationIdAndStatusInOrderByCreatedAtAsc(
                eq(organization.getId()), anyList())).thenReturn(List.of(request));
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), admin.getId()))
                .thenReturn(Optional.of(new InstitutionMembership(institution, admin, "INSTITUTION_ADMIN")));

        var result = service.inbox(authentication(
                "institution.admin", "ROLE_USER", "ROLE_INSTITUTION_ADMIN"));

        assertEquals(1, result.size());
        assertEquals("STUDENT", result.get(0).requestedRole());
    }

    @Test
    void teacherRequestsAreVisibleToInstitutionAdminsButNotOrganizationAdmins() {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution institution = new Institution(organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        User requester = new User("new.teacher", "teacher@example.test", "New Teacher");
        User institutionAdmin = new User("institution.admin", "institution.admin@example.test", "Institution Admin");
        User organizationAdmin = new User("organization.admin", "organization.admin@example.test", "Organization Admin");
        RoleRequest request = new RoleRequest(
                requester, organization, institution, null, RoleRequestRole.TEACHER);
        setTenant(organization.getId());
        when(requestRepository.findByOrganizationIdAndStatusInOrderByCreatedAtAsc(
                eq(organization.getId()), anyList())).thenReturn(List.of(request));
        when(userRepository.findByUsername("institution.admin")).thenReturn(Optional.of(institutionAdmin));
        when(userRepository.findByUsername("organization.admin")).thenReturn(Optional.of(organizationAdmin));
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(
                institution.getId(), institutionAdmin.getId()))
                .thenReturn(Optional.of(new InstitutionMembership(
                        institution, institutionAdmin, "INSTITUTION_ADMIN")));
        when(organizationMembershipRepository.findByUserIdAndStatusAndRoleIn(
                organizationAdmin.getId(), "ACTIVE", List.of("ORGANIZATION_OWNER", "ORGANIZATION_ADMIN", "ADMIN")))
                .thenReturn(List.of(new OrganizationMembership(
                        organization, organizationAdmin, "ORGANIZATION_ADMIN")));
        when(messageRepository.findByRoleRequestIdOrderByCreatedAtAsc(any())).thenReturn(List.of());

        var institutionAdminInbox = service.inbox(authentication(
                "institution.admin", "ROLE_USER", "ROLE_INSTITUTION_ADMIN"));
        var organizationAdminInbox = service.inbox(authentication(
                "organization.admin", "ROLE_USER", "ROLE_ADMIN"));

        assertEquals(1, institutionAdminInbox.size());
        assertEquals("TEACHER", institutionAdminInbox.get(0).requestedRole());
        assertEquals(List.of(), organizationAdminInbox);
    }

    @Test
    void organizationAdminReceivesInstitutionAdminRequestWithoutAnActiveTenant() {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution institution = new Institution(organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        User requester = new User("new.institution.admin", "new@example.test", "New Institution Admin");
        User admin = new User("org.admin", "admin@example.test", "Organization Admin");
        OrganizationMembership membership = new OrganizationMembership(organization, admin, "ORGANIZATION_ADMIN");
        RoleRequest request = new RoleRequest(
                requester, organization, institution, null, RoleRequestRole.INSTITUTION_ADMIN);
        List<String> adminRoles = List.of("ORGANIZATION_OWNER", "ORGANIZATION_ADMIN", "ADMIN");

        when(userRepository.findByUsername("org.admin")).thenReturn(Optional.of(admin));
        when(organizationMembershipRepository.findByUserIdAndStatusAndRoleIn(
                admin.getId(), "ACTIVE", adminRoles)).thenReturn(List.of(membership));
        when(organizationMembershipRepository.findByOrganizationIdAndUserId(
                organization.getId(), admin.getId())).thenReturn(Optional.of(membership));
        when(requestRepository.findByOrganizationIdAndStatusInOrderByCreatedAtAsc(
                eq(organization.getId()), anyList())).thenReturn(List.of(request));
        when(organizationMembershipRepository.findByOrganizationIdAndStatusAndRoleIn(
                organization.getId(), "ACTIVE", adminRoles)).thenReturn(List.of(membership));
        when(messageRepository.findByRoleRequestIdOrderByCreatedAtAsc(any())).thenReturn(List.of());

        var result = service.inbox(authentication("org.admin", "ROLE_USER", "ROLE_ADMIN"));

        assertEquals(1, result.size());
        assertEquals(List.of(new RoleRequestService.RequestRecipient("org.admin", "ORGANIZATION_ADMIN")),
                result.get(0).reviewRecipients());
    }

    @Test
    void institutionAdminCannotReviewRequestForAnInstitutionTheyDoNotBelongTo() {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution requestedInstitution = new Institution(
                organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        User requester = new User("student.one", "student@example.test", "Student One");
        User admin = new User("institution.admin", "institution.admin@example.test", "Institution Admin");
        RoleRequest request = new RoleRequest(
                requester, organization, requestedInstitution, null, RoleRequestRole.TEACHER);
        setTenant(organization.getId());
        when(userRepository.findByUsername("institution.admin")).thenReturn(Optional.of(admin));
        when(requestRepository.findByOrganizationIdAndStatusInOrderByCreatedAtAsc(
                eq(organization.getId()), anyList())).thenReturn(List.of(request));
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(
                requestedInstitution.getId(), admin.getId())).thenReturn(Optional.empty());

        var result = service.inbox(authentication(
                "institution.admin", "ROLE_USER", "ROLE_INSTITUTION_ADMIN"));

        assertEquals(List.of(), result);
    }

    @Test
    void organizationAdminCannotApproveStudentRequest() throws Exception {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution institution = new Institution(organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        SchoolClass schoolClass = new SchoolClass(institution, "Grade 8A", "G8A");
        User requester = new User("student.one", "student@example.test", "Student One");
        User admin = new User("org.admin", "admin@example.test", "Org Admin");
        RoleRequest request = new RoleRequest(
                requester, organization, institution, schoolClass, RoleRequestRole.STUDENT);
        setField(request, "id", "student-request");
        setField(request, "version", 1L);
        when(requestRepository.findById("student-request")).thenReturn(Optional.of(request));
        when(userRepository.findByUsername("org.admin")).thenReturn(Optional.of(admin));
        setTenant(organization.getId());

        assertThrows(AccessDeniedException.class, () -> service.review(
                authentication("org.admin", "ROLE_USER", "ROLE_ADMIN"),
                "student-request",
                new RoleRequestService.ReviewRequest("APPROVE", "Approved", 1L)));
    }

    @Test
    void organizationAdminCanApproveInstitutionAdminRequest() throws Exception {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution institution = new Institution(organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        User requester = new User("new.institution.admin", "institution.admin@example.test", "New Institution Admin");
        User admin = new User("org.admin", "admin@example.test", "Org Admin");
        RoleRequest request = new RoleRequest(
                requester, organization, institution, null, RoleRequestRole.INSTITUTION_ADMIN);
        setField(request, "id", "institution-admin-request");
        setField(request, "version", 1L);
        when(requestRepository.findById("institution-admin-request")).thenReturn(Optional.of(request));
        when(userRepository.findByUsername("org.admin")).thenReturn(Optional.of(admin));
        when(organizationMembershipRepository.findByOrganizationIdAndUserId(organization.getId(), admin.getId()))
                .thenReturn(Optional.of(new OrganizationMembership(organization, admin, "ORGANIZATION_ADMIN")));
        when(organizationMembershipRepository.findByOrganizationIdAndStatusAndRoleIn(
                organization.getId(), "ACTIVE", List.of("ORGANIZATION_OWNER", "ORGANIZATION_ADMIN", "ADMIN")))
                .thenReturn(List.of(new OrganizationMembership(organization, admin, "ORGANIZATION_ADMIN")));
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), requester.getId()))
                .thenReturn(Optional.empty());
        when(messageRepository.findByRoleRequestIdOrderByCreatedAtAsc("institution-admin-request"))
                .thenReturn(List.of());
        setTenant(organization.getId());

        var result = service.review(
                authentication("org.admin", "ROLE_USER", "ROLE_ADMIN"),
                "institution-admin-request",
                new RoleRequestService.ReviewRequest("APPROVE", "Verified appointment", 1L));

        assertEquals("APPROVED", result.status());
        assertEquals("INSTITUTION_ADMIN", result.requestedRole());
        verify(institutionMembershipRepository).save(any(InstitutionMembership.class));
    }

    @Test
    void superAdminCanApproveInstitutionAdminRequest() throws Exception {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution institution = new Institution(organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        User requester = new User("new.institution.admin", "institution.admin@example.test", "New Institution Admin");
        RoleRequest request = new RoleRequest(
                requester, organization, institution, null, RoleRequestRole.INSTITUTION_ADMIN);
        setField(request, "id", "platform-institution-admin-request");
        setField(request, "version", 1L);
        when(requestRepository.findById("platform-institution-admin-request")).thenReturn(Optional.of(request));
        when(institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), requester.getId()))
                .thenReturn(Optional.empty());
        when(organizationMembershipRepository.findByOrganizationIdAndStatusAndRoleIn(
                organization.getId(), "ACTIVE", List.of("ORGANIZATION_OWNER", "ORGANIZATION_ADMIN", "ADMIN")))
                .thenReturn(List.of());
        when(messageRepository.findByRoleRequestIdOrderByCreatedAtAsc("platform-institution-admin-request"))
                .thenReturn(List.of());

        var result = service.review(
                authentication("platform.admin", "ROLE_USER", "ROLE_ADMIN", "ROLE_SUPER_ADMIN"),
                "platform-institution-admin-request",
                new RoleRequestService.ReviewRequest("APPROVE", "Verified appointment", 1L));

        assertEquals("APPROVED", result.status());
        assertEquals("INSTITUTION_ADMIN", result.requestedRole());
        assertEquals(institution.getId(), result.institutionId());
        verify(institutionMembershipRepository).save(any(InstitutionMembership.class));
    }

    @Test
    void administratorRoleRequestsAreRoutedToPlatformSuperAdmin() {
        Organization organization = new Organization("North Academy", "NORTH");
        User requester = new User("new.admin", "new.admin@example.test", "New Admin");
        RoleRequest request = new RoleRequest(
                requester, organization, null, null, RoleRequestRole.ORGANIZATION_ADMIN);
        when(requestRepository.findByRequestedRoleAndStatusInOrderByCreatedAtAsc(
                eq(RoleRequestRole.ORGANIZATION_ADMIN), anyList())).thenReturn(List.of(request));
        when(messageRepository.findByRoleRequestIdOrderByCreatedAtAsc(any())).thenReturn(List.of());

        var result = service.inbox(authentication("platform.admin", "ROLE_USER", "ROLE_ADMIN", "ROLE_SUPER_ADMIN"));

        assertEquals(1, result.size());
        assertEquals("ORGANIZATION_ADMIN", result.get(0).requestedRole());
    }

    @Test
    void superAdminInboxIncludesInstitutionAdminRequestsForOversight() {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution institution = new Institution(
                organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        RoleRequest request = new RoleRequest(
                new User("new.admin", "new.admin@example.test", "New Institution Admin"),
                organization, institution, null, RoleRequestRole.INSTITUTION_ADMIN);
        when(requestRepository.findByRequestedRoleAndStatusInOrderByCreatedAtAsc(
                eq(RoleRequestRole.ORGANIZATION_ADMIN), anyList())).thenReturn(List.of());
        when(requestRepository.findByRequestedRoleAndStatusInOrderByCreatedAtAsc(
                eq(RoleRequestRole.INSTITUTION_ADMIN), anyList())).thenReturn(List.of(request));
        when(organizationMembershipRepository.findByOrganizationIdAndStatusAndRoleIn(
                organization.getId(), "ACTIVE", List.of("ORGANIZATION_OWNER", "ORGANIZATION_ADMIN", "ADMIN")))
                .thenReturn(List.of());
        when(messageRepository.findByRoleRequestIdOrderByCreatedAtAsc(any())).thenReturn(List.of());

        var result = service.inbox(
                authentication("platform.admin", "ROLE_USER", "ROLE_ADMIN", "ROLE_SUPER_ADMIN"));

        assertEquals(1, result.size());
        assertEquals("INSTITUTION_ADMIN", result.get(0).requestedRole());
        assertEquals("North Campus", result.get(0).institutionName());
    }

    @Test
    void superAdminCanListOrganizationAdminRequestsAcrossAllStatuses() throws Exception {
        Organization organization = new Organization("North Academy", "NORTH");
        User requester = new User("new.admin", "new.admin@example.test", "New Admin");
        RoleRequest pendingRequest = new RoleRequest(
                requester, organization, null, null, RoleRequestRole.ORGANIZATION_ADMIN);
        RoleRequest approvedRequest = new RoleRequest(
                new User("approved.admin", "approved@example.test", "Approved Admin"),
                organization, null, null, RoleRequestRole.ORGANIZATION_ADMIN);
        approvedRequest.transitionTo(RoleRequestStatus.APPROVED, null);
        setField(pendingRequest, "id", "pending-request");
        setField(approvedRequest, "id", "approved-request");
        when(requestRepository.findByRequestedRoleOrderByCreatedAtDesc(RoleRequestRole.ORGANIZATION_ADMIN))
                .thenReturn(List.of(pendingRequest, approvedRequest));
        when(messageRepository.findByRoleRequestIdOrderByCreatedAtAsc(any())).thenReturn(List.of());

        var result = service.organizationAdminRequests(
                authentication("platform.admin", "ROLE_USER", "ROLE_ADMIN", "ROLE_SUPER_ADMIN"));

        assertEquals(2, result.size());
        assertEquals(List.of("PENDING", "APPROVED"), result.stream().map(
                RoleRequestService.RequestDetails::status).toList());
    }

    @Test
    void nonSuperAdminCannotListAllOrganizationAdminRequests() {
        assertThrows(AccessDeniedException.class, () -> service.organizationAdminRequests(
                authentication("org.admin", "ROLE_USER", "ROLE_ADMIN")));
    }

    @Test
    void institutionLookupQueriesWithInstitutionStatusEnum() {
        Organization organization = new Organization("North Academy", "NORTH");
        Institution institution = new Institution(
                organization, "North Campus", "NORTH-CAMPUS", InstitutionType.SCHOOL);
        when(organizationRepository.findById(organization.getId())).thenReturn(Optional.of(organization));
        when(institutionRepository.findByOrganizationIdAndStatusOrderByName(
                organization.getId(), InstitutionStatus.ACTIVE)).thenReturn(List.of(institution));

        var result = service.institutionsForOrganization(organization.getId());

        assertEquals(1, result.size());
        assertEquals(institution.getId(), result.get(0).id());
        assertEquals("North Campus", result.get(0).name());
        verify(institutionRepository).findByOrganizationIdAndStatusOrderByName(
                organization.getId(), InstitutionStatus.ACTIVE);
    }

    @Test
    void organizationAdminRoleCannotBeRequestedWithInstitutionScope() {
        User requester = new User("new.admin", "new.admin@example.test", "New Admin");
        Organization organization = new Organization("North Academy", "NORTH");
        when(userRepository.findByUsername("new.admin")).thenReturn(Optional.of(requester));
        when(organizationRepository.findById("org-id")).thenReturn(Optional.of(organization));

        assertThrows(ResponseStatusException.class, () -> service.submit(
                authentication("new.admin", "ROLE_USER"),
                new RoleRequestService.SubmitRequest(
                        "org-id", "ORGANIZATION_ADMIN", "institution-id", null, null)));
    }

    private static UsernamePasswordAuthenticationToken authentication(String username, String... authorities) {
        return UsernamePasswordAuthenticationToken.authenticated(
                username,
                null,
                java.util.Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList());
    }

    private static void setTenant(String organizationId) {
        TenantContext.setCurrentTenantId(organizationId);
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
