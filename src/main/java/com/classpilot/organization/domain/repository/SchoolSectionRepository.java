package com.classpilot.organization.domain.repository;

import com.classpilot.organization.domain.model.SchoolSection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SchoolSectionRepository extends JpaRepository<SchoolSection, String> {
    long countByStatus(String status);
    List<SchoolSection> findBySchoolClass_IdAndStatusOrderByName(String classId, String status);
    Optional<SchoolSection> findByIdAndStatus(String id, String status);
    Optional<SchoolSection> findBySchoolClass_IdAndCodeIgnoreCase(String classId, String code);
    boolean existsBySchoolClass_IdAndCodeIgnoreCase(String classId, String code);
}
