package com.classpilot.shared.learning.application;

import com.classpilot.organization.domain.enums.InstitutionStatus;
import com.classpilot.organization.domain.enums.OrganizationStatus;
import com.classpilot.organization.domain.model.Institution;
import com.classpilot.organization.domain.model.SchoolClass;
import com.classpilot.organization.domain.model.SchoolSection;
import com.classpilot.organization.domain.repository.OrganizationRepository;
import com.classpilot.organization.domain.repository.SchoolClassRepository;
import com.classpilot.organization.domain.repository.SchoolSectionRepository;
import com.classpilot.shared.identity.domain.model.ClassStudentMembership;
import com.classpilot.shared.identity.domain.model.InstitutionMembership;
import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassStudentMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassTeacherAssignmentRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.InstitutionMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import com.classpilot.shared.learning.domain.AssessmentResult;
import com.classpilot.shared.learning.domain.AttendanceRecord;
import com.classpilot.shared.learning.domain.AttendanceStatus;
import com.classpilot.shared.learning.domain.ClassAssessment;
import com.classpilot.shared.learning.domain.StudentAchievement;
import com.classpilot.shared.learning.infrastructure.AssessmentResultRepository;
import com.classpilot.shared.learning.infrastructure.AttendanceRecordRepository;
import com.classpilot.shared.learning.infrastructure.ClassAssessmentRepository;
import com.classpilot.shared.learning.infrastructure.StudentAchievementRepository;
import com.classpilot.shared.security.OrganizationAuthorization;
import com.classpilot.student.domain.model.StudentProfile;
import com.classpilot.student.infrastructure.StudentProfileRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ClassLearningService {

    private final SchoolClassRepository schoolClassRepository;
    private final OrganizationRepository organizationRepository;
    private final SchoolSectionRepository schoolSectionRepository;
    private final ClassStudentMembershipRepository classStudentMembershipRepository;
    private final ClassTeacherAssignmentRepository classTeacherAssignmentRepository;
    private final InstitutionMembershipRepository institutionMembershipRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final UserRepository userRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final ClassAssessmentRepository classAssessmentRepository;
    private final AssessmentResultRepository assessmentResultRepository;
    private final StudentAchievementRepository studentAchievementRepository;
    private final OrganizationAuthorization organizationAuthorization;

    public ClassLearningService(
            SchoolClassRepository schoolClassRepository,
            OrganizationRepository organizationRepository,
            SchoolSectionRepository schoolSectionRepository,
            ClassStudentMembershipRepository classStudentMembershipRepository,
            ClassTeacherAssignmentRepository classTeacherAssignmentRepository,
            InstitutionMembershipRepository institutionMembershipRepository,
            StudentProfileRepository studentProfileRepository,
            UserRepository userRepository,
            AttendanceRecordRepository attendanceRecordRepository,
            ClassAssessmentRepository classAssessmentRepository,
            AssessmentResultRepository assessmentResultRepository,
            StudentAchievementRepository studentAchievementRepository,
            OrganizationAuthorization organizationAuthorization) {
        this.schoolClassRepository = schoolClassRepository;
        this.organizationRepository = organizationRepository;
        this.schoolSectionRepository = schoolSectionRepository;
        this.classStudentMembershipRepository = classStudentMembershipRepository;
        this.classTeacherAssignmentRepository = classTeacherAssignmentRepository;
        this.institutionMembershipRepository = institutionMembershipRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.userRepository = userRepository;
        this.attendanceRecordRepository = attendanceRecordRepository;
        this.classAssessmentRepository = classAssessmentRepository;
        this.assessmentResultRepository = assessmentResultRepository;
        this.studentAchievementRepository = studentAchievementRepository;
        this.organizationAuthorization = organizationAuthorization;
    }

    @Transactional(readOnly = true)
    public List<AssignedClassOption> listAssignedClasses() {
        User teacher = currentUser();
        return classTeacherAssignmentRepository.findByTeacher_IdAndStatus(teacher.getId(), "ACTIVE").stream()
                .filter(assignment -> {
                    SchoolClass schoolClass = assignment.getSchoolClass();
                    return "ACTIVE".equals(schoolClass.getStatus())
                            && "ACTIVE".equals(schoolClass.getInstitution().getStatus().name())
                            && "ACTIVE".equals(schoolClass.getInstitution().getOrganization().getStatus().name())
                            && isActiveTeacherForClass(teacher, schoolClass);
                })
                .distinct()
                .sorted(Comparator.comparing(
                        assignment -> assignment.getSchoolClass().getName(),
                        String.CASE_INSENSITIVE_ORDER))
                .map(assignment -> {
                    SchoolClass schoolClass = assignment.getSchoolClass();
                    return new AssignedClassOption(
                            schoolClass.getId(),
                            schoolClass.getName(),
                            schoolClass.getCode(),
                            schoolClass.getInstitution().getId(),
                            schoolClass.getInstitution().getName(),
                            assignment.isClassTeacher(),
                            assignment.getSection() == null ? null : assignment.getSection().getName(),
                            assignment.getTeachingSubject());
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ClassOption> listInstitutionClasses(String institutionId) {
        if (!organizationAuthorization.canManageInstitutionClasses(institutionId)) {
            throw new AccessDeniedException("Institution administrator access is required");
        }
        return schoolClassRepository.findByInstitution_IdAndStatusOrderByName(institutionId, "ACTIVE").stream()
                .filter(schoolClass -> "ACTIVE".equals(schoolClass.getInstitution().getStatus().name())
                        && "ACTIVE".equals(schoolClass.getInstitution().getOrganization().getStatus().name()))
                .map(schoolClass -> new ClassOption(
                        schoolClass.getId(),
                        schoolClass.getName(),
                        schoolClass.getCode(),
                        schoolClass.getInstitution().getId(),
                        schoolClass.getInstitution().getName()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ClassOption> listOrganizationClasses(String organizationId) {
        if (!organizationAuthorization.canManage(organizationId)) {
            throw new AccessDeniedException("Organization administrator access is required");
        }
        if (organizationRepository.findById(organizationId)
                .filter(organization -> organization.getStatus() == OrganizationStatus.ACTIVE)
                .isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found");
        }
        return schoolClassRepository
                .findByInstitution_Organization_IdAndStatusOrderByName(organizationId, "ACTIVE")
                .stream()
                .filter(schoolClass -> "ACTIVE".equals(schoolClass.getInstitution().getStatus().name()))
                .map(schoolClass -> new ClassOption(
                        schoolClass.getId(),
                        schoolClass.getName(),
                        schoolClass.getCode(),
                        schoolClass.getInstitution().getId(),
                        schoolClass.getInstitution().getName()))
                .toList();
    }

    @Transactional(readOnly = true)
    public ClassDashboard dashboard(String classId) {
        SchoolClass schoolClass = requireClassAccess(classId);
        LocalDate today = LocalDate.now();
        List<ClassStudentMembership> students = activeStudents(classId);
        Map<String, AttendanceRecord> todayRecords = new HashMap<>();
        attendanceRecordRepository.findBySchoolClass_IdAndAttendanceDateOrderByStudent_DisplayName(classId, today)
                .forEach(record -> todayRecords.put(record.getStudent().getId(), record));

        long present = countAttendance(todayRecords, AttendanceStatus.PRESENT);
        long absent = countAttendance(todayRecords, AttendanceStatus.ABSENT);
        long late = countAttendance(todayRecords, AttendanceStatus.LATE);
        long excused = countAttendance(todayRecords, AttendanceStatus.EXCUSED);
        List<AssessmentResult> classResults = assessmentResultRepository.findByClassId(classId);
        Map<String, PerformanceAccumulator> performance = new HashMap<>();
        for (AssessmentResult result : classResults) {
            performance.computeIfAbsent(result.getStudent().getId(), ignored -> new PerformanceAccumulator())
                    .add(result.getScore(), result.getAssessment().getMaximumScore());
        }
        List<TopPerformer> topPerformers = students.stream()
                .map(membership -> {
                    PerformanceAccumulator accumulator = performance.get(membership.getStudent().getId());
                    return accumulator == null ? null : new TopPerformer(
                            membership.getStudent().getId(),
                            membership.getStudent().getDisplayName(),
                            accumulator.average());
                })
                .filter(performer -> performer != null)
                .sorted(Comparator.comparing(TopPerformer::averagePercentage).reversed())
                .limit(5)
                .toList();

        BigDecimal classAverage = performance.values().stream()
                .map(PerformanceAccumulator::average)
                .filter(value -> value != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long assessedStudents = performance.values().stream()
                .filter(accumulator -> accumulator.average() != null)
                .count();
        if (assessedStudents > 0) {
            classAverage = classAverage.divide(BigDecimal.valueOf(assessedStudents), 2, RoundingMode.HALF_UP);
        } else {
            classAverage = null;
        }

        return new ClassDashboard(
                schoolClass.getId(),
                schoolClass.getName(),
                schoolClass.getInstitution().getName(),
                today,
                students.size(),
                present,
                absent,
                late,
                excused,
                Math.max(0, students.size() - present - absent - late - excused),
                classAverage,
                topPerformers);
    }

    @Transactional(readOnly = true)
    public List<StudentSummary> roster(String classId) {
        requireClassAccess(classId);
        return activeStudents(classId).stream().map(this::toStudentSummary).toList();
    }

    @Transactional(readOnly = true)
    public StudentClassDetails studentDetails(String classId, String studentId) {
        SchoolClass schoolClass = requireClassAccess(classId);
        ClassStudentMembership membership = activeStudent(classId, studentId);
        StudentSummary summary = toStudentSummary(membership);
        List<AttendanceEntry> attendance = attendanceRecordRepository
                .findBySchoolClass_IdAndStudent_IdOrderByAttendanceDateDesc(classId, studentId)
                .stream()
                .map(this::toAttendanceEntry)
                .toList();
        List<ResultEntry> results = assessmentResultRepository.findByClassId(classId).stream()
                .filter(result -> result.getStudent().getId().equals(studentId))
                .map(this::toResultEntry)
                .toList();
        List<AchievementEntry> achievements = studentAchievementRepository
                .findBySchoolClass_IdOrderByAchievementDateDesc(classId).stream()
                .filter(achievement -> achievement.getStudent().getId().equals(studentId))
                .map(this::toAchievementEntry)
                .toList();
        return new StudentClassDetails(
                schoolClass.getId(), schoolClass.getName(), summary, attendance, results, achievements);
    }

    @Transactional(readOnly = true)
    public List<AttendanceEntry> attendance(String classId, LocalDate date) {
        SchoolClass schoolClass = requireClassAccess(classId);
        LocalDate attendanceDate = date == null ? LocalDate.now() : date;
        Map<String, AttendanceRecord> records = new HashMap<>();
        attendanceRecordRepository.findBySchoolClass_IdAndAttendanceDateOrderByStudent_DisplayName(
                classId, attendanceDate).forEach(record -> records.put(record.getStudent().getId(), record));
        return activeStudents(classId).stream()
                .map(student -> {
                    AttendanceRecord record = records.get(student.getStudent().getId());
                    Institution classInstitution = schoolClass.getInstitution();
                    return new AttendanceEntry(
                            student.getStudent().getId(),
                            student.getStudent().getDisplayName(),
                            schoolClass.getName(),
                            classId,
                            student.getSection() == null ? null : student.getSection().getName(),
                            attendanceDate,
                            record == null ? null : record.getStatus(),
                            record == null ? null : record.getNote(),
                            classInstitution.getOrganization().getId(),
                            classInstitution.getOrganization().getName(),
                            classInstitution.getId(),
                            classInstitution.getName(),
                            classInstitution.getInstitutionType().name());
                })
                .toList();
    }

    @Transactional
    public List<AttendanceEntry> recordAttendance(String classId, LocalDate date, List<AttendanceInput> entries) {
        SchoolClass schoolClass = requireClassAccess(classId);
        if (date == null || date.isAfter(LocalDate.now())) {
            throw badRequest("Attendance date is required and cannot be in the future");
        }
        if (entries == null || entries.isEmpty()) {
            throw badRequest("At least one attendance entry is required");
        }
        User actor = currentUser();
        Set<String> seenStudents = new HashSet<>();
        for (AttendanceInput input : entries) {
            if (input == null || input.studentId() == null || input.status() == null
                    || !seenStudents.add(input.studentId())) {
                throw badRequest("Attendance entries must contain unique students and a valid status");
            }
            ClassStudentMembership membership = activeStudent(classId, input.studentId());
            var existing = attendanceRecordRepository.findBySchoolClass_IdAndStudent_IdAndAttendanceDate(
                    classId, input.studentId(), date);
            AttendanceRecord record = existing.orElseGet(() -> new AttendanceRecord(
                    schoolClass,
                    membership.getSection(),
                    membership.getStudent(),
                    actor,
                    date,
                    input.status(),
                    input.note()));
            if (existing.isPresent()) {
                record.update(membership.getSection(), actor, input.status(), input.note());
            }
            attendanceRecordRepository.save(record);
        }
        return attendance(classId, date);
    }

    @Transactional(readOnly = true)
    public List<AssessmentEntry> assessments(String classId) {
        requireClassAccess(classId);
        return classAssessmentRepository.findBySchoolClass_IdOrderByAssessmentDateDesc(classId).stream()
                .map(this::toAssessmentEntry)
                .toList();
    }

    @Transactional
    public AssessmentEntry createAssessment(
            String classId,
            String title,
            String description,
            LocalDate date,
            BigDecimal maximumScore,
            String sectionId) {
        SchoolClass schoolClass = requireClassAccess(classId);
        if (title == null || title.isBlank() || title.trim().length() > 120
                || date == null || maximumScore == null || maximumScore.signum() <= 0
                || maximumScore.scale() > 2 || maximumScore.precision() > 8
                || description != null && description.length() > 500) {
            throw badRequest("Assessment title, date, and a positive maximum score are required");
        }
        SchoolSection section = optionalSection(sectionId, schoolClass);
        ClassAssessment assessment = classAssessmentRepository.save(new ClassAssessment(
                schoolClass, section, currentUser(), title, description, date, maximumScore));
        return toAssessmentEntry(assessment);
    }

    @Transactional(readOnly = true)
    public List<ResultEntry> results(String classId, String assessmentId) {
        requireClassAccess(classId);
        ClassAssessment assessment = assessmentInClass(assessmentId, classId);
        return assessmentResultRepository.findByAssessment_IdOrderByStudent_DisplayName(assessment.getId())
                .stream()
                .map(this::toResultEntry)
                .toList();
    }

    @Transactional
    public List<ResultEntry> recordResults(String classId, String assessmentId, List<ResultInput> entries) {
        requireClassAccess(classId);
        ClassAssessment assessment = assessmentInClass(assessmentId, classId);
        if (entries == null || entries.isEmpty()) {
            throw badRequest("At least one assessment result is required");
        }
        User actor = currentUser();
        Set<String> seenStudents = new HashSet<>();
        for (ResultInput input : entries) {
            if (input == null || input.studentId() == null || input.score() == null
                    || input.score().signum() < 0
                    || input.score().compareTo(assessment.getMaximumScore()) > 0
                    || input.score().scale() > 2 || input.score().precision() > 8
                    || input.feedback() != null && input.feedback().length() > 500
                    || !seenStudents.add(input.studentId())) {
                throw badRequest("Result entries must be unique and scores must be within the assessment maximum");
            }
            ClassStudentMembership membership = activeStudent(classId, input.studentId());
            if (assessment.getSection() != null
                    && (membership.getSection() == null
                            || !assessment.getSection().getId().equals(membership.getSection().getId()))) {
                throw badRequest("Student is not enrolled in the assessment division");
            }
            var existing = assessmentResultRepository.findByAssessment_IdAndStudent_Id(
                    assessmentId, input.studentId());
            AssessmentResult result = existing.orElseGet(() -> new AssessmentResult(
                    assessment, membership.getStudent(), actor, input.score(), input.feedback()));
            if (existing.isPresent()) result.update(actor, input.score(), input.feedback());
            assessmentResultRepository.save(result);
        }
        return results(classId, assessmentId);
    }

    @Transactional(readOnly = true)
    public List<AchievementEntry> achievements(String classId) {
        requireClassAccess(classId);
        return studentAchievementRepository.findBySchoolClass_IdOrderByAchievementDateDesc(classId).stream()
                .map(this::toAchievementEntry)
                .toList();
    }

    @Transactional
    public AchievementEntry addAchievement(
            String classId,
            String studentId,
            String title,
            String category,
            String description,
            LocalDate date) {
        SchoolClass schoolClass = requireClassAccess(classId);
        if (title == null || title.isBlank() || title.trim().length() > 120
                || category == null || category.isBlank() || category.trim().length() > 40
                || description != null && description.length() > 1000
                || date == null || date.isAfter(LocalDate.now())) {
            throw badRequest("Achievement title, category, and a valid date are required");
        }
        ClassStudentMembership membership = activeStudent(classId, studentId);
        StudentAchievement achievement = studentAchievementRepository.save(new StudentAchievement(
                schoolClass, membership.getStudent(), currentUser(), title, category, description, date));
        return toAchievementEntry(achievement);
    }

    @Transactional(readOnly = true)
    public MyLearningData myLearning() {
        User student = currentUser();
        if (!hasAuthority("ROLE_STUDENT")) {
            throw new AccessDeniedException("Student access is required");
        }
        List<StudentInstitution> institutions = institutionMembershipRepository
                .findByUser_IdAndStatusAndRoleOrderByInstitution_Name(student.getId(), "ACTIVE", "STUDENT")
                .stream()
                .map(InstitutionMembership::getInstitution)
                .filter(institution -> institution.getStatus() == InstitutionStatus.ACTIVE
                        && institution.getOrganization().getStatus() == OrganizationStatus.ACTIVE)
                .map(this::toStudentInstitution)
                .toList();
        Set<String> institutionIds = institutions.stream()
                .map(StudentInstitution::institutionId)
                .collect(java.util.stream.Collectors.toSet());
        List<AttendanceEntry> attendance = attendanceRecordRepository
                .findByStudent_IdOrderByAttendanceDateDesc(student.getId()).stream()
                .filter(record -> institutionIds.contains(
                        record.getSchoolClass().getInstitution().getId()))
                .map(this::toAttendanceEntry)
                .toList();
        List<ResultEntry> results = assessmentResultRepository
                .findByStudent_IdOrderByAssessment_AssessmentDateDesc(student.getId()).stream()
                .filter(result -> institutionIds.contains(
                        result.getAssessment().getSchoolClass().getInstitution().getId()))
                .map(this::toResultEntry)
                .toList();
        List<AchievementEntry> achievements = studentAchievementRepository
                .findByStudent_IdOrderByAchievementDateDesc(student.getId()).stream()
                .filter(achievement -> institutionIds.contains(
                        achievement.getSchoolClass().getInstitution().getId()))
                .map(this::toAchievementEntry)
                .toList();
        return new MyLearningData(institutions, attendance, results, achievements);
    }

    private StudentInstitution toStudentInstitution(Institution institution) {
        return new StudentInstitution(
                institution.getId(),
                institution.getName(),
                institution.getInstitutionType().name(),
                institution.getOrganization().getId(),
                institution.getOrganization().getName());
    }

    // Preserve these scopes: platform admins are platform-wide, organization/institution admins stay in scope,
    // teachers only access actively assigned classes, and student records are always resolved from the signed-in user.
    private SchoolClass requireClassAccess(String classId) {
        SchoolClass schoolClass = schoolClassRepository.findByIdAndStatus(classId, "ACTIVE")
                .filter(candidate -> "ACTIVE".equals(candidate.getInstitution().getStatus().name())
                        && "ACTIVE".equals(candidate.getInstitution().getOrganization().getStatus().name()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Class not found"));
        if (organizationAuthorization.canManageInstitutionClasses(schoolClass.getInstitution().getId())) {
            return schoolClass;
        }
        User teacher = currentUser();
        if (hasAuthority("ROLE_TEACHER") && isActiveTeacherForClass(teacher, schoolClass)) {
            return schoolClass;
        }
        throw new AccessDeniedException("Access to this class is not granted");
    }

    private boolean isActiveTeacherForClass(User teacher, SchoolClass schoolClass) {
        boolean hasActiveAssignment = classTeacherAssignmentRepository
                .existsBySchoolClass_IdAndTeacher_IdAndStatus(
                        schoolClass.getId(), teacher.getId(), "ACTIVE");
        return hasActiveAssignment && institutionMembershipRepository
                .findByInstitutionIdAndUserId(schoolClass.getInstitution().getId(), teacher.getId())
                .filter(membership -> "ACTIVE".equals(membership.getStatus())
                        && "TEACHER".equals(membership.getRole()))
                .isPresent();
    }

    private List<ClassStudentMembership> activeStudents(String classId) {
        return classStudentMembershipRepository.findBySchoolClass_IdAndStatus(classId, "ACTIVE").stream()
                .sorted(Comparator.comparing(
                        membership -> membership.getStudent().getDisplayName(),
                        String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private ClassStudentMembership activeStudent(String classId, String studentId) {
        return classStudentMembershipRepository.findBySchoolClass_IdAndStudent_Id(classId, studentId)
                .filter(membership -> "ACTIVE".equals(membership.getStatus()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student is not in this class"));
    }

    private ClassAssessment assessmentInClass(String assessmentId, String classId) {
        ClassAssessment assessment = classAssessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
        if (!assessment.getSchoolClass().getId().equals(classId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found");
        }
        return assessment;
    }

    private SchoolSection optionalSection(String sectionId, SchoolClass schoolClass) {
        if (sectionId == null || sectionId.isBlank()) return null;
        return schoolSectionRepository.findByIdAndStatus(sectionId, "ACTIVE")
                .filter(section -> section.getSchoolClass().getId().equals(schoolClass.getId()))
                .orElseThrow(() -> badRequest("Assessment division must belong to the selected class"));
    }

    private StudentSummary toStudentSummary(ClassStudentMembership membership) {
        StudentProfile profile = studentProfileRepository.findByInstitution_IdAndStudent_Id(
                membership.getSchoolClass().getInstitution().getId(),
                membership.getStudent().getId()).orElse(null);
        return new StudentSummary(
                membership.getStudent().getId(),
                membership.getStudent().getDisplayName(),
                profile == null ? null : profile.getAdmissionNumber(),
                profile == null ? null : profile.getGeneralRegisterNumber(),
                membership.getSection() == null ? null : membership.getSection().getId(),
                membership.getSection() == null ? null : membership.getSection().getName());
    }

    private AttendanceEntry toAttendanceEntry(AttendanceRecord record) {
        Institution institution = record.getSchoolClass().getInstitution();
        return new AttendanceEntry(
                record.getStudent().getId(),
                record.getStudent().getDisplayName(),
                record.getSchoolClass().getName(),
                record.getSchoolClass().getId(),
                record.getSection() == null ? null : record.getSection().getName(),
                record.getAttendanceDate(),
                record.getStatus(),
                record.getNote(),
                institution.getOrganization().getId(),
                institution.getOrganization().getName(),
                institution.getId(),
                institution.getName(),
                institution.getInstitutionType().name());
    }

    private AssessmentEntry toAssessmentEntry(ClassAssessment assessment) {
        return new AssessmentEntry(
                assessment.getId(),
                assessment.getSchoolClass().getId(),
                assessment.getSchoolClass().getName(),
                assessment.getSection() == null ? null : assessment.getSection().getId(),
                assessment.getSection() == null ? null : assessment.getSection().getName(),
                assessment.getTitle(),
                assessment.getDescription(),
                assessment.getAssessmentDate(),
                assessment.getMaximumScore());
    }

    private ResultEntry toResultEntry(AssessmentResult result) {
        BigDecimal percentage = result.getScore()
                .multiply(BigDecimal.valueOf(100))
                .divide(result.getAssessment().getMaximumScore(), 2, RoundingMode.HALF_UP);
        Institution institution = result.getAssessment().getSchoolClass().getInstitution();
        return new ResultEntry(
                result.getId(),
                result.getAssessment().getId(),
                result.getAssessment().getTitle(),
                result.getAssessment().getAssessmentDate(),
                result.getAssessment().getSchoolClass().getId(),
                result.getAssessment().getSchoolClass().getName(),
                result.getAssessment().getMaximumScore(),
                result.getScore(),
                percentage,
                result.getFeedback(),
                institution.getOrganization().getId(),
                institution.getOrganization().getName(),
                institution.getId(),
                institution.getName(),
                institution.getInstitutionType().name());
    }

    private AchievementEntry toAchievementEntry(StudentAchievement achievement) {
        Institution institution = achievement.getSchoolClass().getInstitution();
        return new AchievementEntry(
                achievement.getId(),
                achievement.getSchoolClass().getId(),
                achievement.getSchoolClass().getName(),
                achievement.getStudent().getId(),
                achievement.getStudent().getDisplayName(),
                achievement.getTitle(),
                achievement.getCategory(),
                achievement.getDescription(),
                achievement.getAchievementDate(),
                institution.getOrganization().getId(),
                institution.getOrganization().getName(),
                institution.getId(),
                institution.getName(),
                institution.getInstitutionType().name());
    }

    private long countAttendance(Map<String, AttendanceRecord> records, AttendanceStatus status) {
        return records.values().stream().filter(record -> status == record.getStatus()).count();
    }

    private User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Authentication is required");
        }
        return userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("Authenticated user is unavailable"));
    }

    private boolean hasAuthority(String authority) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(authority::equals);
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    public record ClassOption(
            String classId, String className, String classCode, String institutionId, String institutionName) {
    }

    public record AssignedClassOption(
            String classId,
            String className,
            String classCode,
            String institutionId,
            String institutionName,
            boolean classTeacher,
            String divisionName,
            String teachingSubject) {
    }

    public record ClassDashboard(
            String classId,
            String className,
            String institutionName,
            LocalDate date,
            int totalStudents,
            long present,
            long absent,
            long late,
            long excused,
            long notRecorded,
            BigDecimal averagePercentage,
            List<TopPerformer> topPerformers) {
    }

    public record TopPerformer(String studentId, String name, BigDecimal averagePercentage) {
    }

    public record StudentSummary(
            String studentId,
            String name,
            String admissionNumber,
            String generalRegisterNumber,
            String sectionId,
            String sectionName) {
    }

    public record StudentClassDetails(
            String classId,
            String className,
            StudentSummary student,
            List<AttendanceEntry> attendance,
            List<ResultEntry> results,
            List<AchievementEntry> achievements) {
    }

    public record AttendanceInput(String studentId, AttendanceStatus status, String note) {
    }

    public record AttendanceEntry(
            String studentId,
            String studentName,
            String className,
            String classId,
            String sectionName,
            LocalDate date,
            AttendanceStatus status,
            String note,
            String organizationId,
            String organizationName,
            String institutionId,
            String institutionName,
            String institutionType) {
    }

    public record AssessmentInput(
            String title,
            String description,
            LocalDate date,
            BigDecimal maximumScore,
            String sectionId) {
    }

    public record AssessmentEntry(
            String assessmentId,
            String classId,
            String className,
            String sectionId,
            String sectionName,
            String title,
            String description,
            LocalDate date,
            BigDecimal maximumScore) {
    }

    public record ResultInput(String studentId, BigDecimal score, String feedback) {
    }

    public record ResultEntry(
            String resultId,
            String assessmentId,
            String assessmentTitle,
            LocalDate assessmentDate,
            String classId,
            String className,
            BigDecimal maximumScore,
            BigDecimal score,
            BigDecimal percentage,
            String feedback,
            String organizationId,
            String organizationName,
            String institutionId,
            String institutionName,
            String institutionType) {
    }

    public record AchievementInput(
            String studentId, String title, String category, String description, LocalDate date) {
    }

    public record AchievementEntry(
            String achievementId,
            String classId,
            String className,
            String studentId,
            String studentName,
            String title,
            String category,
            String description,
            LocalDate date,
            String organizationId,
            String organizationName,
            String institutionId,
            String institutionName,
            String institutionType) {
    }

    public record MyLearningData(
            List<StudentInstitution> institutions,
            List<AttendanceEntry> attendance,
            List<ResultEntry> results,
            List<AchievementEntry> achievements) {
    }

    public record StudentInstitution(
            String institutionId,
            String institutionName,
            String institutionType,
            String organizationId,
            String organizationName) {
    }

    private static final class PerformanceAccumulator {
        private final List<BigDecimal> percentages = new ArrayList<>();

        private void add(BigDecimal score, BigDecimal maximumScore) {
            percentages.add(score.multiply(BigDecimal.valueOf(100))
                    .divide(maximumScore, 2, RoundingMode.HALF_UP));
        }

        private BigDecimal average() {
            if (percentages.isEmpty()) return null;
            return percentages.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(percentages.size()), 2, RoundingMode.HALF_UP);
        }
    }
}
