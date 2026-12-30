package com.classpilot.shared.identity.infrastructure.persistence.repository;

import com.classpilot.shared.identity.domain.model.OrganizationMembership;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrganizationMembershipRepository extends JpaRepository<OrganizationMembership, String> {
    Optional<OrganizationMembership> findByOrganizationIdAndUserId(String organizationId, String userId);

    List<OrganizationMembership> findByOrganizationIdAndStatus(String organizationId, String status);

    List<OrganizationMembership> findByOrganizationIdAndStatusAndRoleIn(
            String organizationId,
            String status,
            List<String> roles);

    List<OrganizationMembership> findByUserIdAndStatusAndRoleIn(
            String userId,
            String status,
            List<String> roles);
}
