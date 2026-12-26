package com.classpilot.student.infrastructure;

import com.classpilot.student.domain.model.StudentGuardian;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudentGuardianRepository extends JpaRepository<StudentGuardian, String> {
    List<StudentGuardian> findByStudentProfile_IdOrderByPrimaryContactDescName(String profileId);
    @Query("""
            select guardian.phone
            from StudentGuardian guardian
            where guardian.studentProfile.institution.id = :institutionId
              and lower(trim(guardian.studentProfile.student.displayName)) = lower(trim(:studentName))
            """)
    List<String> findPhonesByInstitutionAndStudentName(
            @Param("institutionId") String institutionId, @Param("studentName") String studentName);
    void deleteByStudentProfile_Id(String profileId);
}
