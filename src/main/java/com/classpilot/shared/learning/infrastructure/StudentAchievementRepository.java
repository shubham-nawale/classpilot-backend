package com.classpilot.shared.learning.infrastructure;

import com.classpilot.shared.learning.domain.StudentAchievement;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentAchievementRepository extends JpaRepository<StudentAchievement, String> {
    List<StudentAchievement> findBySchoolClass_IdOrderByAchievementDateDesc(String classId);
    List<StudentAchievement> findByStudent_IdOrderByAchievementDateDesc(String studentId);
}
