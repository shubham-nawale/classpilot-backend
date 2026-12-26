package com.classpilot.student.infrastructure;

import com.classpilot.student.domain.model.StudentProfile;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentProfileRepository extends JpaRepository<StudentProfile, String> {
    List<StudentProfile> findByInstitution_IdOrderByStudent_DisplayName(String institutionId);
    Optional<StudentProfile> findByIdAndInstitution_Id(String profileId, String institutionId);
    Optional<StudentProfile> findByInstitution_IdAndStudent_Id(String institutionId, String userId);
    boolean existsByInstitution_IdAndStudent_DisplayNameIgnoreCaseAndDateOfBirth(
            String institutionId, String displayName, java.time.LocalDate dateOfBirth);
    boolean existsByInstitution_IdAndAdmissionNumber(String institutionId, String admissionNumber);
    boolean existsByInstitution_IdAndGeneralRegisterNumber(String institutionId, String generalRegisterNumber);
    boolean existsByInstitution_IdAndGeneralRegisterNumberIgnoreCase(String institutionId, String generalRegisterNumber);
}
