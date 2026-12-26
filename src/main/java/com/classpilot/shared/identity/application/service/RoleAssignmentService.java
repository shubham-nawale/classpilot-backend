package com.classpilot.shared.identity.application.service;

import com.classpilot.organization.domain.enums.InstitutionStatus;
import com.classpilot.organization.domain.enums.OrganizationStatus;
import com.classpilot.organization.domain.model.Institution;
import com.classpilot.organization.domain.model.Organization;
import com.classpilot.organization.domain.repository.InstitutionRepository;
import com.classpilot.organization.domain.repository.OrganizationRepository;
import com.classpilot.shared.identity.domain.model.InstitutionMembership;
import com.classpilot.shared.identity.domain.model.OrganizationMembership;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassStudentMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassTeacherAssignmentRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.InstitutionMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.OrganizationMembershipRepository;
import com.classpilot.shared.security.OrganizationAuthorization;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RoleAssignmentService {

    private static final List<String> ORGANIZATION_ROLES = List.of(
            "ORGANIZATION_OWNER", "ORGANIZATION_ADMIN", "MEMBER");
    private static final List<String> INSTITUTION_ROLES = List.of(
            "INSTITUTION_ADMIN", "TEACHER", "ACCOUNTANT", "STUDENT", "PARENT", "MEMBER");
    private static final List<String> INSTITUTION_ADMIN_EDITABLE_ROLES = List.of(
            "TEACHER", "ACCOUNTANT", "STUDENT", "PARENT", "MEMBER");

    private final OrganizationMembershipRepository organizationMembershipRepository;
    private final InstitutionMembershipRepository institutionMembershipRepository;
    private final OrganizationRepository organizationRepository;
    private final InstitutionRepository institutionRepository;
    private final ClassStudentMembershipRepository classStudentMembershipRepository;
    private final ClassTeacherAssignmentRepository classTeacherAssignmentRepository;
    private final OrganizationAuthorization organizationAuthorization;

    public RoleAssignmentService(
            OrganizationMembershipRepository organizationMembershipRepository,
            InstitutionMembershipRepository institutionMembershipRepository,
            OrganizationRepository organizationRepository,
            InstitutionRepository institutionRepository,
            ClassStudentMembershipRepository classStudentMembershipRepository,
            ClassTeacherAssignmentRepository classTeacherAssignmentRepository,
            OrganizationAuthorization organizationAuthorization) {
        this.organizationMembershipRepository = organizationMembershipRepository;
        this.institutionMembershipRepository = institutionMembershipRepository;
        this.organizationRepository = organizationRepository;
        this.institutionRepository = institutionRepository;
        this.classStudentMembershipRepository = classStudentMembershipRepository;
        this.classTeacherAssignmentRepository = classTeacherAssignmentRepository;
        this.organizationAuthorization = organizationAuthorization;
    }

    @Transactional(readOnly = true)
    public List<RoleAssignment> listOrganizationAssignments(Authentication authentication, String organizationId) {
        requireOrganizationManager(organizationId);
        activeOrganization(organizationId);
        List<RoleAssignment> assignments = new ArrayList<>();
        organizationMembershipRepository.findByOrganizationIdAndStatus(organizationId, "ACTIVE")
                .stream()
                .map(membership -> toOrganizationAssignment(authentication, membership))
                .forEach(assignments::add);
        institutionRepository.findByOrganizationIdAndStatusOrderByName(
                        organizationId, InstitutionStatus.ACTIVE)
                .forEach(institution -> institutionMembershipRepository
                        .findByInstitutionIdAndStatus(institution.getId(), "ACTIVE")
                        .stream()
                        .map(membership -> toInstitutionAssignment(authentication, membership))
                        .forEach(assignments::add));
        return assignments.stream()
                .filter(assignment -> assignment.userStatus().equals("ACTIVE"))
                .sorted(Comparator.comparing(RoleAssignment::scopeName)
                        .thenComparing(RoleAssignment::displayName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RoleAssignment> listInstitutionAssignments(Authentication authentication, String institutionId) {
        requireInstitutionManager(institutionId);
        activeInstitution(institutionId);
        return institutionMembershipRepository.findByInstitutionIdAndStatus(institutionId, "ACTIVE")
                .stream()
                .map(membership -> toInstitutionAssignment(authentication, membership))
                .filter(assignment -> assignment.userStatus().equals("ACTIVE"))
                .sorted(Comparator.comparing(RoleAssignment::displayName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Transactional
    public RoleAssignment updateOrganizationRole(
            Authentication authentication,
            String organizationId,
            String userId,
            UpdateRole command) {
        requireOrganizationManager(organizationId);
        OrganizationMembership membership = activeOrganizationMembership(organizationId, userId);
        requireNotSelf(authentication, membership.getUser().getUsername());
        String role = validateRole(command.role(), isPlatformAdmin(authentication)
                ? ORGANIZATION_ROLES
                : List.of("ORGANIZATION_ADMIN", "MEMBER"));
        if ("ORGANIZATION_OWNER".equals(membership.getRole()) && !isPlatformAdmin(authentication)) {
            throw new AccessDeniedException("Only a platform administrator can change an organization owner role");
        }
        checkVersion(membership.getVersion(), command.expectedVersion());
        membership.grantRole(role);
        saveWithVersionCheck(() -> organizationMembershipRepository.saveAndFlush(membership));
        return toOrganizationAssignment(authentication, membership);
    }

    @Transactional
    public RoleAssignment revokeOrganizationRole(
            Authentication authentication,
            String organizationId,
            String userId,
            Long expectedVersion) {
        requireOrganizationManager(organizationId);
        OrganizationMembership membership = activeOrganizationMembership(organizationId, userId);
        requireNotSelf(authentication, membership.getUser().getUsername());
        if ("ORGANIZATION_OWNER".equals(membership.getRole()) && !isPlatformAdmin(authentication)) {
            throw new AccessDeniedException("Only a platform administrator can revoke an organization owner role");
        }
        checkVersion(membership.getVersion(), expectedVersion);
        membership.revoke();
        saveWithVersionCheck(() -> organizationMembershipRepository.saveAndFlush(membership));
        return toOrganizationAssignment(authentication, membership);
    }

    @Transactional
    public RoleAssignment updateInstitutionRole(
            Authentication authentication,
            String institutionId,
            String userId,
            UpdateRole command) {
        requireInstitutionManager(institutionId);
        InstitutionMembership membership = activeInstitutionMembership(institutionId, userId);
        requireNotSelf(authentication, membership.getUser().getUsername());
        boolean hasOrganizationAdminAccess = organizationAuthorization.canManage(
                membership.getInstitution().getOrganization().getId());
        List<String> allowedRoles = isPlatformAdmin(authentication) || hasOrganizationAdminAccess
                ? INSTITUTION_ROLES
                : INSTITUTION_ADMIN_EDITABLE_ROLES;
        String role = validateRole(command.role(), allowedRoles);
        if ("INSTITUTION_ADMIN".equals(membership.getRole())
                && !isPlatformAdmin(authentication) && !hasOrganizationAdminAccess) {
            throw new AccessDeniedException("Only an organization administrator can change an institution admin role");
        }
        checkVersion(membership.getVersion(), command.expectedVersion());
        revokeClassAccessForRoleChange(membership, role);
        membership.grantRole(role);
        saveWithVersionCheck(() -> institutionMembershipRepository.saveAndFlush(membership));
        return toInstitutionAssignment(authentication, membership);
    }

    @Transactional
    public RoleAssignment revokeInstitutionRole(
            Authentication authentication,
            String institutionId,
            String userId,
            Long expectedVersion) {
        requireInstitutionManager(institutionId);
        InstitutionMembership membership = activeInstitutionMembership(institutionId, userId);
        requireNotSelf(authentication, membership.getUser().getUsername());
        boolean canManageInstitutionAdmins = isPlatformAdmin(authentication)
                || organizationAuthorization.canManage(membership.getInstitution().getOrganization().getId());
        if ("INSTITUTION_ADMIN".equals(membership.getRole()) && !canManageInstitutionAdmins) {
            throw new AccessDeniedException("Only an organization administrator can revoke an institution admin role");
        }
        checkVersion(membership.getVersion(), expectedVersion);
        revokeClassAccessForRoleChange(membership, null);
        membership.revoke();
        saveWithVersionCheck(() -> institutionMembershipRepository.saveAndFlush(membership));
        return toInstitutionAssignment(authentication, membership);
    }

    private RoleAssignment toOrganizationAssignment(
            Authentication authentication,
            OrganizationMembership membership) {
        boolean platformAdmin = isPlatformAdmin(authentication);
        boolean canEdit = !isSelf(authentication, membership.getUser().getUsername())
                && (!"ORGANIZATION_OWNER".equals(membership.getRole()) || platformAdmin);
        List<String> roles = canEdit
                ? platformAdmin ? ORGANIZATION_ROLES : List.of("ORGANIZATION_ADMIN", "MEMBER")
                : List.of();
        return new RoleAssignment(
                membership.getUser().getId(),
                membership.getUser().getUsername(),
                membership.getUser().getDisplayName(),
                membership.getUser().getStatus().name(),
                "ORGANIZATION",
                membership.getOrganization().getId(),
                membership.getOrganization().getName(),
                membership.getRole(),
                membership.getStatus(),
                membership.getVersion(),
                canEdit,
                canEdit,
                roles);
    }

    private RoleAssignment toInstitutionAssignment(
            Authentication authentication,
            InstitutionMembership membership) {
        boolean platformAdmin = isPlatformAdmin(authentication);
        boolean organizationAdmin = organizationAuthorization.canManage(
                membership.getInstitution().getOrganization().getId());
        boolean canManageRole = !isSelf(authentication, membership.getUser().getUsername())
                && (!"INSTITUTION_ADMIN".equals(membership.getRole())
                        || platformAdmin || organizationAdmin);
        List<String> roles = canManageRole
                ? platformAdmin || organizationAdmin ? INSTITUTION_ROLES : INSTITUTION_ADMIN_EDITABLE_ROLES
                : List.of();
        return new RoleAssignment(
                membership.getUser().getId(),
                membership.getUser().getUsername(),
                membership.getUser().getDisplayName(),
                membership.getUser().getStatus().name(),
                "INSTITUTION",
                membership.getInstitution().getId(),
                membership.getInstitution().getName(),
                membership.getRole(),
                membership.getStatus(),
                membership.getVersion(),
                canManageRole,
                canManageRole,
                roles);
    }

    private OrganizationMembership activeOrganizationMembership(String organizationId, String userId) {
        return organizationMembershipRepository.findByOrganizationIdAndUserId(organizationId, userId)
                .filter(membership -> "ACTIVE".equals(membership.getStatus()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Active role assignment not found"));
    }

    private InstitutionMembership activeInstitutionMembership(String institutionId, String userId) {
        return institutionMembershipRepository.findByInstitutionIdAndUserId(institutionId, userId)
                .filter(membership -> "ACTIVE".equals(membership.getStatus()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Active role assignment not found"));
    }

    private Organization activeOrganization(String organizationId) {
        Organization organization = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));
        if (organization.getStatus() != OrganizationStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found");
        }
        return organization;
    }

    private Institution activeInstitution(String institutionId) {
        Institution institution = institutionRepository.findById(institutionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Institution not found"));
        if (institution.getStatus() != InstitutionStatus.ACTIVE
                || institution.getOrganization().getStatus() != OrganizationStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Institution not found");
        }
        return institution;
    }

    private void requireOrganizationManager(String organizationId) {
        if (!organizationAuthorization.canManage(organizationId)) {
            throw new AccessDeniedException("Organization administrator access is required");
        }
    }

    private void requireInstitutionManager(String institutionId) {
        if (!organizationAuthorization.canManageInstitutionClasses(institutionId)) {
            throw new AccessDeniedException("Administrator access to this institution is required");
        }
    }

    private String validateRole(String role, List<String> allowedRoles) {
        String normalizedRole = role == null ? "" : role.trim().toUpperCase(Locale.ROOT);
        if (!allowedRoles.contains(normalizedRole)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role is not assignable in this scope");
        }
        return normalizedRole;
    }

    private void requireNotSelf(Authentication authentication, String targetUsername) {
        if (isSelf(authentication, targetUsername)) {
            throw new AccessDeniedException("Administrators cannot modify their own role assignments");
        }
    }

    private boolean isSelf(Authentication authentication, String targetUsername) {
        return authentication != null
                && authentication.getName().equalsIgnoreCase(targetUsername);
    }

    private boolean isPlatformAdmin(Authentication authentication) {
        return authentication != null
                && authentication.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .anyMatch("ROLE_SUPER_ADMIN"::equals);
    }

    private void checkVersion(Long currentVersion, Long expectedVersion) {
        if (currentVersion == null || !Objects.equals(currentVersion, expectedVersion)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Role assignment changed; refresh and try again");
        }
    }

    private void revokeClassAccessForRoleChange(InstitutionMembership membership, String nextRole) {
        String institutionId = membership.getInstitution().getId();
        String userId = membership.getUser().getId();
        if ("TEACHER".equals(membership.getRole()) && !"TEACHER".equals(nextRole)) {
            var assignments = classTeacherAssignmentRepository
                    .findByTeacher_IdAndSchoolClass_Institution_IdAndStatus(userId, institutionId, "ACTIVE");
            assignments.forEach(assignment -> assignment.revoke());
            classTeacherAssignmentRepository.saveAll(assignments);
        }
        if ("STUDENT".equals(membership.getRole()) && !"STUDENT".equals(nextRole)) {
            var memberships = classStudentMembershipRepository
                    .findByStudent_IdAndSchoolClass_Institution_IdAndStatus(userId, institutionId, "ACTIVE");
            memberships.forEach(classMembership -> classMembership.revoke());
            classStudentMembershipRepository.saveAll(memberships);
        }
    }

    private void saveWithVersionCheck(Runnable save) {
        try {
            save.run();
        } catch (org.springframework.orm.ObjectOptimisticLockingFailureException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Role assignment changed; refresh and try again", exception);
        }
    }

    public record UpdateRole(String role, Long expectedVersion) {
    }

    public record RoleAssignment(
            String userId,
            String username,
            String displayName,
            String userStatus,
            String scopeType,
            String scopeId,
            String scopeName,
            String role,
            String status,
            Long version,
            boolean canEdit,
            boolean canRevoke,
            List<String> allowedRoles) {
    }
}
