package com.classpilot.shared.identity.infrastructure.persistence.repository;

import com.classpilot.shared.identity.domain.model.InstitutionMembership;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InstitutionMembershipRepository extends JpaRepository<InstitutionMembership, String> {
    Optional<InstitutionMembership> findByInstitutionIdAndUserId(String institutionId, String userId);
}
