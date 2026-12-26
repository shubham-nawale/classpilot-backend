package com.classpilot.shared.learning.infrastructure;

import com.classpilot.shared.learning.domain.AssessmentResult;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssessmentResultRepository extends JpaRepository<AssessmentResult, String> {
    List<AssessmentResult> findByAssessment_IdOrderByStudent_DisplayName(String assessmentId);
    List<AssessmentResult> findByStudent_IdOrderByAssessment_AssessmentDateDesc(String studentId);
    Optional<AssessmentResult> findByAssessment_IdAndStudent_Id(String assessmentId, String studentId);

    @Query("select result from AssessmentResult result "
            + "where result.assessment.schoolClass.id = :classId "
            + "order by result.assessment.assessmentDate desc")
    List<AssessmentResult> findByClassId(@Param("classId") String classId);
}
