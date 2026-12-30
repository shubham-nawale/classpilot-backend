package com.classpilot.shared.learning.infrastructure;

import com.classpilot.shared.learning.domain.ClassAssessment;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClassAssessmentRepository extends JpaRepository<ClassAssessment, String> {
    List<ClassAssessment> findBySchoolClass_IdOrderByAssessmentDateDesc(String classId);
}
