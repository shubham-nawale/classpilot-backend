package com.classpilot.student.infrastructure;

import com.classpilot.student.domain.model.StudentAddress;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentAddressRepository extends JpaRepository<StudentAddress, String> {
    List<StudentAddress> findByStudentProfile_IdOrderByPrimaryAddressDescAddressType(String profileId);
    void deleteByStudentProfile_Id(String profileId);
}
