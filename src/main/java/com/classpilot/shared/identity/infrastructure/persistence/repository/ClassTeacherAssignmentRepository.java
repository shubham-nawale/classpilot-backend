package com.classpilot.shared.identity.infrastructure.persistence.repository;

import com.classpilot.shared.identity.domain.model.ClassTeacherAssignment;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClassTeacherAssignmentRepository extends JpaRepository<ClassTeacherAssignment, String> {
    List<ClassTeacherAssignment> findBySchoolClass_IdAndStatus(String schoolClassId, String status);
    List<ClassTeacherAssignment> findByTeacher_IdAndStatus(String teacherId, String status);
    List<ClassTeacherAssignment> findByTeacher_IdAndSchoolClass_Institution_IdAndStatus(
            String teacherId, String institutionId, String status);
    boolean existsBySchoolClass_IdAndTeacher_IdAndStatus(String schoolClassId, String teacherId, String status);
    Optional<ClassTeacherAssignment> findBySchoolClass_IdAndTeacher_Id(String schoolClassId, String teacherId);
}
