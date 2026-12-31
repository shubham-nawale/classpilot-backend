package com.classpilot.shared.identity.infrastructure.persistence.repository;

import com.classpilot.organization.domain.enums.InstitutionStatus;
import com.classpilot.organization.domain.enums.OrganizationStatus;
import com.classpilot.shared.identity.domain.model.InstitutionMembership;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;

public interface InstitutionMembershipRepository extends JpaRepository<InstitutionMembership, String> {
    Optional<InstitutionMembership> findByInstitutionIdAndUserId(String institutionId, String userId);

    List<InstitutionMembership> findByInstitutionIdAndStatus(String institutionId, String status);

    List<InstitutionMembership> findByUser_IdAndStatusAndRoleOrderByInstitution_Name(
            String userId, String status, String role);

    List<InstitutionMembership> findByInstitutionIdAndStatusAndRoleOrderByUser_DisplayName(
            String institutionId, String status, String role);

    @Query("select count(distinct membership.user.id) from InstitutionMembership membership "
            + "where membership.status = 'ACTIVE' and membership.role = 'STUDENT' "
            + "and membership.institution.status = :institutionStatus "
            + "and membership.institution.organization.status = :organizationStatus")
    long countDistinctActiveStudentsAcrossActiveInstitutions(
            @Param("institutionStatus") InstitutionStatus institutionStatus,
            @Param("organizationStatus") OrganizationStatus organizationStatus);
}
