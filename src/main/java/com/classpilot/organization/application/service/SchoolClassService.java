package com.classpilot.organization.application.service;

import com.classpilot.organization.domain.model.Institution;
import com.classpilot.organization.domain.model.SchoolClass;
import com.classpilot.organization.domain.repository.InstitutionRepository;
import com.classpilot.organization.domain.repository.SchoolClassRepository;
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
    private final UserRepository userRepository;
    private final InstitutionMembershipRepository institutionMembershipRepository;
    private final ClassTeacherAssignmentRepository classTeacherAssignmentRepository;
    private final OrganizationAuthorization organizationAuthorization;

    public SchoolClassService(
            SchoolClassRepository schoolClassRepository,
            InstitutionRepository institutionRepository,
            UserRepository userRepository,
            InstitutionMembershipRepository institutionMembershipRepository,
            ClassTeacherAssignmentRepository classTeacherAssignmentRepository,
            OrganizationAuthorization organizationAuthorization) {
        this.schoolClassRepository = schoolClassRepository;
        this.institutionRepository = institutionRepository;
        this.userRepository = userRepository;
        this.institutionMembershipRepository = institutionMembershipRepository;
        this.classTeacherAssignmentRepository = classTeacherAssignmentRepository;
        this.organizationAuthorization = organizationAuthorization;
    }

    @Transactional
    public SchoolClass create(String institutionId, String name, String code) {
        Institution institution = activeInstitution(institutionId);
        requireOrganizationAdmin(institution.getOrganization().getId());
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
        SchoolClass schoolClass = activeClass(classId);
        requireOrganizationAdmin(schoolClass.getInstitution().getOrganization().getId());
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
        if (!classTeacherAssignmentRepository.existsBySchoolClass_IdAndTeacher_IdAndStatus(
                classId, teacherUserId, "ACTIVE")) {
            classTeacherAssignmentRepository.save(new ClassTeacherAssignment(schoolClass, teacher));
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

    private void requireOrganizationAdmin(String organizationId) {
        if (!organizationAuthorization.canManage(organizationId)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Organization administrator access is required");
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
}
