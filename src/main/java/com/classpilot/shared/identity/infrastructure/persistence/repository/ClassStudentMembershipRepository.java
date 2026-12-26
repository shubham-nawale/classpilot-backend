package com.classpilot.shared.identity.infrastructure.persistence.repository;

import com.classpilot.shared.identity.domain.model.ClassStudentMembership;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClassStudentMembershipRepository extends JpaRepository<ClassStudentMembership, String> {
    List<ClassStudentMembership> findBySchoolClass_IdAndStatus(String schoolClassId, String status);
    Optional<ClassStudentMembership> findBySchoolClass_IdAndStudent_Id(String schoolClassId, String studentId);
    List<ClassStudentMembership> findByStudent_IdAndSchoolClass_Institution_IdAndStatus(
            String studentId, String institutionId, String status);
    List<ClassStudentMembership> findByStudent_IdAndSchoolClass_Institution_Id(
            String studentId, String institutionId);
    List<ClassStudentMembership> findByStudent_IdAndSchoolClass_Institution_IdAndStatusOrderBySchoolClass_Name(
            String studentId, String institutionId, String status);
}
