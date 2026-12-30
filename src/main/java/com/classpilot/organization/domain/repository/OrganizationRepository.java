package com.classpilot.organization.domain.repository;

import com.classpilot.organization.domain.model.Organization;
import com.classpilot.organization.domain.enums.OrganizationStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrganizationRepository extends JpaRepository<Organization, String> {

    Optional<Organization> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    long countByStatus(OrganizationStatus status);

    List<Organization> findByStatusOrderByNameAsc(OrganizationStatus status);
}
