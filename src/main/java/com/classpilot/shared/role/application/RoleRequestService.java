package com.classpilot.shared.role.application;

import com.classpilot.organization.domain.model.Institution;
import com.classpilot.organization.domain.model.Organization;
import com.classpilot.organization.domain.model.SchoolClass;
import com.classpilot.organization.domain.enums.InstitutionStatus;
import com.classpilot.organization.domain.repository.InstitutionRepository;
import com.classpilot.organization.domain.repository.OrganizationRepository;
import com.classpilot.organization.domain.repository.SchoolClassRepository;
import com.classpilot.shared.identity.domain.model.ClassStudentMembership;
import com.classpilot.shared.identity.domain.model.InstitutionMembership;
import com.classpilot.shared.identity.domain.model.OrganizationMembership;
import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.domain.enums.UserStatus;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassStudentMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.InstitutionMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.OrganizationMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import com.classpilot.shared.role.domain.RoleRequest;
import com.classpilot.shared.role.domain.RoleRequestMessage;
import com.classpilot.shared.role.domain.RoleRequestRole;
import com.classpilot.shared.role.domain.RoleRequestStatus;
import com.classpilot.shared.role.infrastructure.RoleRequestMessageRepository;
import com.classpilot.shared.role.infrastructure.RoleRequestRepository;
import com.classpilot.shared.tenant.TenantContext;
import java.time.Instant;
import java.util.ArrayList;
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
public class RoleRequestService {

    private static final List<RoleRequestStatus> OPEN_STATUSES =
            List.of(RoleRequestStatus.PENDING, RoleRequestStatus.NEEDS_INFORMATION);
    private static final List<String> ORGANIZATION_ADMIN_ROLES =
            List.of("ORGANIZATION_OWNER", "ORGANIZATION_ADMIN", "ADMIN");

    private final RoleRequestRepository requestRepository;
    private final RoleRequestMessageRepository messageRepository;
    private final OrganizationRepository organizationRepository;
    private final InstitutionRepository institutionRepository;
    private final SchoolClassRepository schoolClassRepository;
    private final UserRepository userRepository;
    private final OrganizationMembershipRepository organizationMembershipRepository;
    private final InstitutionMembershipRepository institutionMembershipRepository;
    private final ClassStudentMembershipRepository classStudentMembershipRepository;

    public RoleRequestService(
            RoleRequestRepository requestRepository,
            RoleRequestMessageRepository messageRepository,
            OrganizationRepository organizationRepository,
            InstitutionRepository institutionRepository,
            SchoolClassRepository schoolClassRepository,
            UserRepository userRepository,
            OrganizationMembershipRepository organizationMembershipRepository,
            InstitutionMembershipRepository institutionMembershipRepository,
            ClassStudentMembershipRepository classStudentMembershipRepository) {
        this.requestRepository = requestRepository;
        this.messageRepository = messageRepository;
        this.organizationRepository = organizationRepository;
        this.institutionRepository = institutionRepository;
        this.schoolClassRepository = schoolClassRepository;
        this.userRepository = userRepository;
        this.organizationMembershipRepository = organizationMembershipRepository;
        this.institutionMembershipRepository = institutionMembershipRepository;
        this.classStudentMembershipRepository = classStudentMembershipRepository;
    }

    @Transactional
    public RequestDetails submit(Authentication authentication, SubmitRequest command) {
        User requester = requirePersistedUser(authentication);
        Organization organization = activeOrganization(command.organizationId());
        RoleRequestRole requestedRole = parseRole(command.role());
        Institution institution = null;
        SchoolClass schoolClass = null;

        if (requestedRole != RoleRequestRole.ORGANIZATION_ADMIN) {
            if (command.institutionId() == null || command.institutionId().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Institution is required for this role");
            }
            institution = activeInstitution(command.institutionId(), organization.getId());
        } else if (command.institutionId() != null || command.classId() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Organization admin requests cannot target an institution or class");
        }

        if (requestedRole == RoleRequestRole.STUDENT) {
            if (command.classId() == null || command.classId().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A class is required for student requests");
            }
            schoolClass = schoolClassRepository.findByIdAndStatus(command.classId(), "ACTIVE")
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Class not found"));
            if (!schoolClass.getInstitution().getId().equals(institution.getId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected class does not belong to the institution");
            }
        } else if (command.classId() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only student requests can target a class");
        }

        rejectExistingRole(requester, organization, institution, requestedRole);
        if (requestRepository.existsByRequester_IdAndOrganization_IdAndInstitution_IdAndSchoolClass_IdAndRequestedRoleAndStatusIn(
                requester.getId(),
                organization.getId(),
                institution == null ? null : institution.getId(),
                schoolClass == null ? null : schoolClass.getId(),
                requestedRole,
                OPEN_STATUSES)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An open request for this role already exists");
        }

        RoleRequest request;
        try {
            request = requestRepository.saveAndFlush(new RoleRequest(
                    requester, organization, institution, schoolClass, requestedRole));
        } catch (org.springframework.dao.DataIntegrityViolationException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "An open request for this role already exists", exception);
        }
        if (command.message() != null && !command.message().isBlank()) {
            messageRepository.save(new RoleRequestMessage(
                    request, requester, requester.getDisplayName(), validateMessage(command.message())));
        }
        return detailsDto(request);
    }

    @Transactional(readOnly = true)
    public List<RequestDetails> mine(Authentication authentication) {
        User requester = findPersistedUser(authentication).orElse(null);
        if (requester == null) {
            return List.of();
        }
        return requestRepository.findByRequesterIdOrderByCreatedAtDesc(requester.getId()).stream()
                .map(this::detailsDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RequestDetails> inbox(Authentication authentication) {
        java.util.Optional<User> actor = findPersistedUser(authentication);
        List<RoleRequest> candidates;
        if (hasAuthority(authentication, "ROLE_SUPER_ADMIN")) {
            candidates = new ArrayList<>();
            candidates.addAll(requestRepository.findByRequestedRoleAndStatusInOrderByCreatedAtAsc(
                    RoleRequestRole.ORGANIZATION_ADMIN, OPEN_STATUSES));
            candidates.addAll(requestRepository.findByRequestedRoleAndStatusInOrderByCreatedAtAsc(
                    RoleRequestRole.INSTITUTION_ADMIN, OPEN_STATUSES));
        } else if (hasAuthority(authentication, "ROLE_ADMIN") && actor.isPresent()) {
            candidates = organizationMembershipRepository.findByUserIdAndStatusAndRoleIn(
                            actor.get().getId(), "ACTIVE", ORGANIZATION_ADMIN_ROLES)
                    .stream()
                    .map(membership -> membership.getOrganization().getId())
                    .distinct()
                    .flatMap(organizationId -> requestRepository
                            .findByOrganizationIdAndStatusInOrderByCreatedAtAsc(organizationId, OPEN_STATUSES)
                            .stream())
                    .toList();
        } else {
            String organizationId = TenantContext.getCurrentTenantId();
            if (organizationId == null || organizationId.isBlank()) {
                return List.of();
            }
            candidates = requestRepository.findByOrganizationIdAndStatusInOrderByCreatedAtAsc(
                    organizationId, OPEN_STATUSES);
        }
        User currentUser = actor.orElse(null);
        return candidates.stream()
                .filter(request -> canReview(authentication, currentUser, request))
                .map(this::detailsDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RequestDetails> organizationAdminRequests(Authentication authentication) {
        if (!hasAuthority(authentication, "ROLE_SUPER_ADMIN")) {
            throw new AccessDeniedException("Only a platform Super Admin can view all organization admin requests");
        }
        return requestRepository
                .findByRequestedRoleOrderByCreatedAtDesc(RoleRequestRole.ORGANIZATION_ADMIN)
                .stream()
                .map(this::detailsDto)
                .toList();
    }

    @Transactional
    public RequestDetails addMessage(Authentication authentication, String requestId, String message) {
        RoleRequest request = loadRequest(requestId);
        User actor = findPersistedUser(authentication).orElse(null);
        boolean isRequester = actor != null && request.getRequester().getId().equals(actor.getId());
        if (!isRequester && !canReview(authentication, actor, request)) {
            throw new AccessDeniedException("Only the requester or an assigned reviewer can access this request");
        }
        if (!OPEN_STATUSES.contains(request.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Resolved requests are read-only");
        }
        String text = validateMessage(message);
        messageRepository.save(new RoleRequestMessage(
                request, actor, actor == null ? authentication.getName() : actor.getDisplayName(), text));
        if (isRequester && request.getStatus() == RoleRequestStatus.NEEDS_INFORMATION) {
            request.transitionTo(RoleRequestStatus.PENDING, null);
            requestRepository.save(request);
        }
        return detailsDto(request);
    }

    @Transactional
    public RequestDetails review(
            Authentication authentication,
            String requestId,
            ReviewRequest command) {
        RoleRequest request = loadRequest(requestId);
        User actor = findPersistedUser(authentication).orElse(null);
        if (!canReview(authentication, actor, request)) {
            throw new AccessDeniedException("You are not an assigned reviewer for this request");
        }
        if (request.getVersion() == null || !Objects.equals(request.getVersion(), command.expectedVersion())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This request changed; refresh it before reviewing");
        }
        if (!OPEN_STATUSES.contains(request.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This request is already resolved");
        }

        String decision = command.decision().trim().toUpperCase(Locale.ROOT);
        RoleRequestStatus newStatus = switch (decision) {
            case "APPROVE" -> RoleRequestStatus.APPROVED;
            case "DECLINE" -> RoleRequestStatus.DECLINED;
            case "REQUEST_INFORMATION" -> RoleRequestStatus.NEEDS_INFORMATION;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported review decision");
        };
        if (command.message() == null || command.message().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A review note is required");
        }

        if (newStatus == RoleRequestStatus.APPROVED) {
            grantRequestedRole(request);
        }
        request.transitionTo(newStatus, actor);
        requestRepository.save(request);
        messageRepository.save(new RoleRequestMessage(
                request, actor, actor == null ? authentication.getName() : actor.getDisplayName(),
                validateMessage(command.message())));
        return detailsDto(request);
    }

    @Transactional(readOnly = true)
    public List<InstitutionSummary> institutionsForOrganization(String organizationId) {
        Organization organization = activeOrganization(organizationId);
        return institutionRepository.findByOrganizationIdAndStatusOrderByName(
                        organization.getId(), InstitutionStatus.ACTIVE)
                .stream()
                .filter(institution -> "ACTIVE".equals(institution.getOrganization().getStatus().name()))
                .map(institution -> new InstitutionSummary(
                        institution.getId(), institution.getName(), institution.getCode()))
                .toList();
    }

    private boolean canReview(Authentication authentication, User actor, RoleRequest request) {
        if (hasAuthority(authentication, "ROLE_SUPER_ADMIN")) {
            return request.getRequestedRole() == RoleRequestRole.ORGANIZATION_ADMIN
                    || request.getRequestedRole() == RoleRequestRole.INSTITUTION_ADMIN;
        }
        if (actor == null) {
            return false;
        }
        if (request.getRequestedRole() == RoleRequestRole.INSTITUTION_ADMIN) {
            return hasAuthority(authentication, "ROLE_ADMIN")
                    && organizationMembershipRepository
                            .findByOrganizationIdAndUserId(request.getOrganization().getId(), actor.getId())
                            .filter(membership -> "ACTIVE".equals(membership.getStatus())
                                    && ORGANIZATION_ADMIN_ROLES.contains(membership.getRole()))
                            .isPresent();
        }
        if (!request.getOrganization().getId().equals(TenantContext.getCurrentTenantId())) {
            return false;
        }
        if (request.getRequestedRole() == RoleRequestRole.ORGANIZATION_ADMIN) {
            return false;
        }
        return hasAuthority(authentication, "ROLE_INSTITUTION_ADMIN")
                && request.getInstitution() != null
                && institutionMembershipRepository
                        .findByInstitutionIdAndUserId(request.getInstitution().getId(), actor.getId())
                        .filter(membership -> "ACTIVE".equals(membership.getStatus())
                                && "INSTITUTION_ADMIN".equals(membership.getRole()))
                        .isPresent();
    }

    private void grantRequestedRole(RoleRequest request) {
        if (request.getRequestedRole() == RoleRequestRole.ORGANIZATION_ADMIN) {
            OrganizationMembership membership = organizationMembershipRepository
                    .findByOrganizationIdAndUserId(
                            request.getOrganization().getId(), request.getRequester().getId())
                    .orElseGet(() -> new OrganizationMembership(
                            request.getOrganization(), request.getRequester(), "ORGANIZATION_ADMIN"));
            if ("ORGANIZATION_OWNER".equals(membership.getRole())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "User is already an organization owner");
            }
            membership.grantRole("ORGANIZATION_ADMIN");
            organizationMembershipRepository.save(membership);
            return;
        }

        Institution institution = request.getInstitution();
        String membershipRole = request.getRequestedRole().name();
        InstitutionMembership membership = institutionMembershipRepository
                .findByInstitutionIdAndUserId(institution.getId(), request.getRequester().getId())
                .orElseGet(() -> new InstitutionMembership(
                        institution, request.getRequester(), membershipRole));
        if ("ACTIVE".equals(membership.getStatus()) && !membership.getRole().equals("MEMBER")
                && !membership.getRole().equals(membershipRole)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "User already has a different role in this institution");
        }
        membership.grantRole(membershipRole);
        institutionMembershipRepository.save(membership);

        if (request.getRequestedRole() == RoleRequestRole.STUDENT) {
            var classMembership = classStudentMembershipRepository
                    .findBySchoolClass_IdAndStudent_Id(
                            request.getSchoolClass().getId(), request.getRequester().getId())
                    .orElseGet(() -> new ClassStudentMembership(
                            request.getSchoolClass(), request.getRequester()));
            classStudentMembershipRepository.save(classMembership);
        }
    }

    private void rejectExistingRole(
            User requester,
            Organization organization,
            Institution institution,
            RoleRequestRole requestedRole) {
        if (requestedRole == RoleRequestRole.ORGANIZATION_ADMIN) {
            organizationMembershipRepository.findByOrganizationIdAndUserId(organization.getId(), requester.getId())
                    .filter(membership -> "ACTIVE".equals(membership.getStatus())
                            && ("ORGANIZATION_OWNER".equals(membership.getRole())
                                    || "ORGANIZATION_ADMIN".equals(membership.getRole())))
                    .ifPresent(membership -> {
                        throw new ResponseStatusException(
                                HttpStatus.CONFLICT, "User already has an organization administrator role");
                    });
            return;
        }
        institutionMembershipRepository.findByInstitutionIdAndUserId(institution.getId(), requester.getId())
                .filter(membership -> "ACTIVE".equals(membership.getStatus())
                        && requestedRole.name().equals(membership.getRole()))
                .ifPresent(membership -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "User already has this institution role");
                });
    }

    private RequestDetails detailsDto(RoleRequest request) {
        return new RequestDetails(
                request.getId(),
                request.getRequester().getId(),
                request.getRequester().getUsername(),
                request.getRequester().getDisplayName(),
                request.getOrganization().getId(),
                request.getOrganization().getName(),
                request.getInstitution() == null ? null : request.getInstitution().getId(),
                request.getInstitution() == null ? null : request.getInstitution().getName(),
                request.getSchoolClass() == null ? null : request.getSchoolClass().getId(),
                request.getSchoolClass() == null ? null : request.getSchoolClass().getName(),
                request.getRequestedRole().name(),
                request.getStatus().name(),
                request.getCreatedAt(),
                request.getUpdatedAt(),
                request.getResolvedAt(),
                request.getVersion(),
                reviewRecipients(request),
                messageRepository.findByRoleRequestIdOrderByCreatedAtAsc(request.getId()).stream()
                        .map(message -> new MessageDetails(
                                message.getId(), message.getAuthorName(), message.getMessage(), message.getCreatedAt()))
                        .toList());
    }

    private List<RequestRecipient> reviewRecipients(RoleRequest request) {
        if (request.getRequestedRole() != RoleRequestRole.INSTITUTION_ADMIN) {
            return List.of();
        }
        return organizationMembershipRepository.findByOrganizationIdAndStatusAndRoleIn(
                        request.getOrganization().getId(), "ACTIVE", ORGANIZATION_ADMIN_ROLES)
                .stream()
                .filter(membership -> membership.getUser().getStatus() == UserStatus.ACTIVE)
                .map(membership -> new RequestRecipient(membership.getUser().getUsername(), membership.getRole()))
                .sorted(java.util.Comparator.comparing(RequestRecipient::username))
                .toList();
    }

    private RoleRequest loadRequest(String requestId) {
        return requestRepository.findById(requestId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Role request not found"));
    }

    private User requirePersistedUser(Authentication authentication) {
        return findPersistedUser(authentication).orElseThrow(() -> new AccessDeniedException(
                "Only a registered user can submit or comment on a role request"));
    }

    private java.util.Optional<User> findPersistedUser(Authentication authentication) {
        return userRepository.findByUsername(authentication.getName())
                .filter(user -> user.getStatus() == UserStatus.ACTIVE);
    }

    private Organization activeOrganization(String organizationId) {
        Organization organization = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));
        if (!"ACTIVE".equals(organization.getStatus().name())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found");
        }
        return organization;
    }

    private Institution activeInstitution(String institutionId, String organizationId) {
        Institution institution = institutionRepository.findById(institutionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Institution not found"));
        if (!institution.getOrganization().getId().equals(organizationId)
                || !"ACTIVE".equals(institution.getStatus().name())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Institution not found in this organization");
        }
        return institution;
    }

    private RoleRequestRole parseRole(String role) {
        try {
            return RoleRequestRole.valueOf(role.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Role must be ORGANIZATION_ADMIN, INSTITUTION_ADMIN, TEACHER, STUDENT, or PARENT");
        }
    }

    private String validateMessage(String message) {
        if (message == null || message.isBlank() || message.trim().length() > 2000) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Message must contain between 1 and 2000 characters");
        }
        return message.trim();
    }

    private boolean hasAuthority(Authentication authentication, String authority) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(authority::equals);
    }

    public record SubmitRequest(
            String organizationId,
            String role,
            String institutionId,
            String classId,
            String message) {
    }

    public record ReviewRequest(String decision, String message, Long expectedVersion) {
    }

    public record RequestDetails(
            String id,
            String requesterUserId,
            String requesterUsername,
            String requesterName,
            String organizationId,
            String organizationName,
            String institutionId,
            String institutionName,
            String classId,
            String className,
            String requestedRole,
            String status,
            Instant createdAt,
            Instant updatedAt,
            Instant resolvedAt,
            Long version,
            List<RequestRecipient> reviewRecipients,
            List<MessageDetails> messages) {
    }

    public record RequestRecipient(String username, String role) {
    }

    public record MessageDetails(String id, String authorName, String message, Instant createdAt) {
    }

    public record InstitutionSummary(String id, String name, String code) {
    }
}
