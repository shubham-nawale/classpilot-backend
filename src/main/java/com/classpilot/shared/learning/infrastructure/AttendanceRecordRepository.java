package com.classpilot.shared.learning.infrastructure;

import com.classpilot.shared.learning.domain.AttendanceRecord;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, String> {
    List<AttendanceRecord> findBySchoolClass_IdAndAttendanceDateOrderByStudent_DisplayName(
            String classId, LocalDate attendanceDate);
    List<AttendanceRecord> findBySchoolClass_IdAndStudent_IdOrderByAttendanceDateDesc(
            String classId, String studentId);
    List<AttendanceRecord> findByStudent_IdOrderByAttendanceDateDesc(String studentId);
    Optional<AttendanceRecord> findBySchoolClass_IdAndStudent_IdAndAttendanceDate(
            String classId, String studentId, LocalDate attendanceDate);
}
