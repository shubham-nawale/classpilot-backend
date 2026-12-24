package com.classpilot.shared.identity.infrastructure.persistence.repository;

import com.classpilot.shared.identity.domain.model.ClassStudentMembership;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClassStudentMembershipRepository extends JpaRepository<ClassStudentMembership, String> {
    Optional<ClassStudentMembership> findBySchoolClass_IdAndStudent_Id(String schoolClassId, String studentId);
}
