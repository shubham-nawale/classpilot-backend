package com.classpilot.organization.domain.repository;

import com.classpilot.organization.domain.model.SchoolClass;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SchoolClassRepository extends JpaRepository<SchoolClass, String> {
    long countByStatus(String status);
    List<SchoolClass> findByInstitution_Organization_IdAndStatusOrderByName(String organizationId, String status);
    List<SchoolClass> findByInstitution_IdAndStatusOrderByName(String institutionId, String status);
    Optional<SchoolClass> findByIdAndStatus(String id, String status);
    Optional<SchoolClass> findByInstitution_IdAndCodeIgnoreCase(String institutionId, String code);
    boolean existsByInstitution_IdAndCodeIgnoreCase(String institutionId, String code);
}
