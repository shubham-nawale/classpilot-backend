package com.classpilot.organization.domain.repository;

import com.classpilot.organization.domain.model.SchoolClass;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SchoolClassRepository extends JpaRepository<SchoolClass, String> {
    List<SchoolClass> findByInstitution_IdAndStatusOrderByName(String institutionId, String status);
    Optional<SchoolClass> findByIdAndStatus(String id, String status);
    boolean existsByInstitution_IdAndCodeIgnoreCase(String institutionId, String code);
}
