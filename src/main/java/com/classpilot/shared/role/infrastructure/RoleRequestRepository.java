package com.classpilot.shared.role.infrastructure;

import com.classpilot.shared.role.domain.RoleRequest;
import com.classpilot.shared.role.domain.RoleRequestRole;
import com.classpilot.shared.role.domain.RoleRequestStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRequestRepository extends JpaRepository<RoleRequest, String> {
    List<RoleRequest> findByRequesterIdOrderByCreatedAtDesc(String requesterId);
    List<RoleRequest> findByOrganizationIdAndStatusInOrderByCreatedAtAsc(
            String organizationId,
            List<RoleRequestStatus> statuses);
    List<RoleRequest> findByRequestedRoleAndStatusInOrderByCreatedAtAsc(
            RoleRequestRole requestedRole,
            List<RoleRequestStatus> statuses);
    List<RoleRequest> findByRequestedRoleOrderByCreatedAtDesc(RoleRequestRole requestedRole);
    boolean existsByRequester_IdAndOrganization_IdAndInstitution_IdAndSchoolClass_IdAndRequestedRoleAndStatusIn(
            String requesterId,
            String organizationId,
            String institutionId,
            String classId,
            RoleRequestRole requestedRole,
            List<RoleRequestStatus> statuses);
    boolean existsByRequester_IdAndOrganization_IdAndInstitution_IdAndSchoolClass_IdAndSection_IdAndRequestedRoleAndStatusIn(
            String requesterId,
            String organizationId,
            String institutionId,
            String classId,
            String sectionId,
            RoleRequestRole requestedRole,
            List<RoleRequestStatus> statuses);
}
