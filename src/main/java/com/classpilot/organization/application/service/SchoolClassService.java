package com.classpilot.organization.application.service;

import com.classpilot.organization.domain.model.Institution;
import com.classpilot.organization.domain.model.SchoolClass;
import com.classpilot.organization.domain.model.SchoolSection;
import com.classpilot.organization.domain.repository.InstitutionRepository;
import com.classpilot.organization.domain.repository.SchoolClassRepository;
import com.classpilot.organization.domain.repository.SchoolSectionRepository;
import com.classpilot.shared.identity.domain.model.ClassTeacherAssignment;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassTeacherAssignmentRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.InstitutionMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import com.classpilot.shared.security.OrganizationAuthorization;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SchoolClassService {

    private final SchoolClassRepository schoolClassRepository;
    private final InstitutionRepository institutionRepository;
    private final SchoolSectionRepository schoolSectionRepository;
    private final UserRepository userRepository;
    private final InstitutionMembershipRepository institutionMembershipRepository;
    private final ClassTeacherAssignmentRepository classTeacherAssignmentRepository;
    private final OrganizationAuthorization organizationAuthorization;

    public SchoolClassService(
            SchoolClassRepository schoolClassRepository,
            InstitutionRepository institutionRepository,
            SchoolSectionRepository schoolSectionRepository,
            UserRepository userRepository,
            InstitutionMembershipRepository institutionMembershipRepository,
            ClassTeacherAssignmentRepository classTeacherAssignmentRepository,
            OrganizationAuthorization organizationAuthorization) {
        this.schoolClassRepository = schoolClassRepository;
        this.institutionRepository = institutionRepository;
        this.schoolSectionRepository = schoolSectionRepository;
        this.userRepository = userRepository;
        this.institutionMembershipRepository = institutionMembershipRepository;
        this.classTeacherAssignmentRepository = classTeacherAssignmentRepository;
        this.organizationAuthorization = organizationAuthorization;
    }

    @Transactional
    public SchoolClass create(String institutionId, String name, String code) {
        Institution institution = activeInstitution(institutionId);
        requireInstitutionClassManager(institutionId);
        if (name == null || name.isBlank() || name.trim().length() > 120) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Class name is required and must be at most 120 characters");
        }
        String normalizedCode = normalizeCode(code);
        if (schoolClassRepository.existsByInstitution_IdAndCodeIgnoreCase(institutionId, normalizedCode)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Class code already exists within institution");
        }
        return schoolClassRepository.save(new SchoolClass(institution, name.trim(), normalizedCode));
    }

    @Transactional
    public void assignTeacher(String classId, String teacherUserId) {
        assignTeacher(classId, teacherUserId, false, null, null);
    }

    @Transactional
    public void assignTeacher(
            String classId,
            String teacherUserId,
            boolean classTeacher,
            String sectionId,
            String teachingSubject) {
        SchoolClass schoolClass = activeClass(classId);
        requireInstitutionClassManager(schoolClass.getInstitution().getId());
        var teacher = userRepository.findById(teacherUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Teacher user not found"));
        var membership = institutionMembershipRepository
                .findByInstitutionIdAndUserId(schoolClass.getInstitution().getId(), teacherUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "User must have an active teacher role in this institution"));
        if (!"ACTIVE".equals(membership.getStatus()) || !"TEACHER".equals(membership.getRole())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "User must have an active teacher role in this institution");
        }
        var section = classTeacher ? activeClassTeacherDivision(classId, sectionId) : null;
        String normalizedSubject = classTeacher ? validateTeachingSubject(teachingSubject) : null;
        var existingAssignment = classTeacherAssignmentRepository
                .findBySchoolClass_IdAndTeacher_Id(classId, teacherUserId);
        if (classTeacher && classTeacherAssignmentRepository
                .findByTeacher_IdAndSchoolClass_Institution_IdAndStatus(
                        teacherUserId, schoolClass.getInstitution().getId(), "ACTIVE")
                .stream()
                .anyMatch(assignment -> assignment.isClassTeacher()
                        && !assignment.getSchoolClass().getId().equals(classId))) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Teacher is already the class teacher for a division in this institution");
        }
        if (existingAssignment.isPresent()) {
            var assignment = existingAssignment.get();
            if (!"ACTIVE".equals(assignment.getStatus())) assignment.activate();
            setClassTeacherDesignation(assignment, classTeacher, section, normalizedSubject);
            saveTeacherAssignment(assignment, classTeacher);
        } else {
            var assignment = new ClassTeacherAssignment(schoolClass, teacher);
            setClassTeacherDesignation(assignment, classTeacher, section, normalizedSubject);
            saveTeacherAssignment(assignment, classTeacher);
        }
    }

    @Transactional(readOnly = true)
    public List<ClassSummary> listActiveClasses(String institutionId) {
        activeInstitution(institutionId);
        return schoolClassRepository.findByInstitution_IdAndStatusOrderByName(institutionId, "ACTIVE")
                .stream()
                .map(schoolClass -> new ClassSummary(
                        schoolClass.getId(), schoolClass.getName(), schoolClass.getCode(),
                        schoolClass.getInstitution().getId()))
                .toList();
    }

    @Transactional
    public SchoolSection createSection(String classId, String name, String code) {
        SchoolClass schoolClass = activeClass(classId);
        requireInstitutionClassManager(schoolClass.getInstitution().getId());
        if (name == null || name.isBlank() || name.trim().length() > 80) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Section name is required and must be at most 80 characters");
        }
        String normalizedCode = normalizeCode(code);
        if (normalizedCode.length() > 30) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Section code must be at most 30 characters");
        }
        if (schoolSectionRepository.existsBySchoolClass_IdAndCodeIgnoreCase(classId, normalizedCode)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Section code already exists in this class");
        }
        return schoolSectionRepository.save(new SchoolSection(schoolClass, name.trim(), normalizedCode));
    }

    @Transactional(readOnly = true)
    public List<SectionSummary> listActiveSections(String classId) {
        SchoolClass schoolClass = activeClass(classId);
        return schoolSectionRepository.findBySchoolClass_IdAndStatusOrderByName(classId, "ACTIVE")
                .stream()
                .map(section -> new SectionSummary(
                        section.getId(), section.getName(), section.getCode(), schoolClass.getId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public SchoolClass activeClass(String classId) {
        return schoolClassRepository.findByIdAndStatus(classId, "ACTIVE")
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Class not found"));
    }

    private Institution activeInstitution(String institutionId) {
        Institution institution = institutionRepository.findById(institutionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Institution not found"));
        if (!"ACTIVE".equals(institution.getStatus().name())
                || !"ACTIVE".equals(institution.getOrganization().getStatus().name())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Institution not found");
        }
        return institution;
    }

    private void requireInstitutionClassManager(String institutionId) {
        if (!organizationAuthorization.canManageInstitutionClasses(institutionId)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Administrator access to this institution is required");
        }
    }

    private SchoolSection activeClassTeacherDivision(String classId, String sectionId) {
        if (sectionId == null || sectionId.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "A division is required for a class teacher");
        }
        SchoolSection section = schoolSectionRepository.findByIdAndStatus(sectionId, "ACTIVE")
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "The selected division must be active and belong to the class"));
        if (!classId.equals(section.getSchoolClass().getId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "The selected division must belong to the selected class");
        }
        return section;
    }

    private String validateTeachingSubject(String teachingSubject) {
        if (teachingSubject == null || teachingSubject.isBlank() || teachingSubject.trim().length() > 100) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "A teaching subject of at most 100 characters is required");
        }
        return teachingSubject.trim();
    }

    private void setClassTeacherDesignation(
            ClassTeacherAssignment assignment,
            boolean classTeacher,
            SchoolSection section,
            String teachingSubject) {
        if (classTeacher) {
            assignment.designateAsClassTeacher(section, teachingSubject);
        } else {
            assignment.clearClassTeacherDesignation();
        }
    }

    private void saveTeacherAssignment(ClassTeacherAssignment assignment, boolean classTeacher) {
        try {
            classTeacherAssignmentRepository.saveAndFlush(assignment);
        } catch (org.springframework.dao.DataIntegrityViolationException exception) {
            if (classTeacher) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Teacher is already the class teacher for a division in this institution",
                        exception);
            }
            throw exception;
        }
    }

    private String normalizeCode(String code) {
        if (code == null || code.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Class code is required");
        }
        String normalized = code.trim().replace(' ', '-').toUpperCase(Locale.ROOT);
        if (!normalized.matches("^[A-Z0-9][A-Z0-9_-]*$") || normalized.length() > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Class code is invalid");
        }
        return normalized;
    }

    public record ClassSummary(String id, String name, String code, String institutionId) {
    }

    public record SectionSummary(String id, String name, String code, String classId) {
    }
}
