package com.classpilot.student.application;

import com.classpilot.organization.domain.model.Institution;
import com.classpilot.organization.domain.model.SchoolClass;
import com.classpilot.organization.domain.model.SchoolSection;
import com.classpilot.organization.domain.repository.InstitutionRepository;
import com.classpilot.organization.domain.repository.SchoolClassRepository;
import com.classpilot.organization.domain.repository.SchoolSectionRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassStudentMembershipRepository;
import com.classpilot.shared.identity.domain.model.ClassStudentMembership;
import com.classpilot.shared.identity.domain.model.InstitutionMembership;
import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassTeacherAssignmentRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.InstitutionMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import com.classpilot.shared.role.domain.RoleRequest;
import com.classpilot.student.domain.model.StudentAddress;
import com.classpilot.student.domain.model.StudentGuardian;
import com.classpilot.student.domain.model.StudentProfile;
import com.classpilot.student.infrastructure.StudentAddressRepository;
import com.classpilot.student.infrastructure.StudentGuardianRepository;
import com.classpilot.student.infrastructure.StudentProfileRepository;
import com.classpilot.shared.security.OrganizationAuthorization;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StudentProfileService {

    private final StudentProfileRepository profileRepository;
    private final StudentGuardianRepository guardianRepository;
    private final StudentAddressRepository addressRepository;
    private final ClassStudentMembershipRepository classStudentMembershipRepository;
    private final ClassTeacherAssignmentRepository classTeacherAssignmentRepository;
    private final InstitutionRepository institutionRepository;
    private final SchoolClassRepository schoolClassRepository;
    private final SchoolSectionRepository schoolSectionRepository;
    private final OrganizationAuthorization organizationAuthorization;
    private final InstitutionMembershipRepository institutionMembershipRepository;
    private final UserRepository userRepository;

    public StudentProfileService(
            StudentProfileRepository profileRepository,
            StudentGuardianRepository guardianRepository,
            StudentAddressRepository addressRepository,
            ClassStudentMembershipRepository classStudentMembershipRepository,
            ClassTeacherAssignmentRepository classTeacherAssignmentRepository,
            InstitutionRepository institutionRepository,
            SchoolClassRepository schoolClassRepository,
            SchoolSectionRepository schoolSectionRepository,
            OrganizationAuthorization organizationAuthorization,
            InstitutionMembershipRepository institutionMembershipRepository,
            UserRepository userRepository) {
        this.profileRepository = profileRepository;
        this.guardianRepository = guardianRepository;
        this.addressRepository = addressRepository;
        this.classStudentMembershipRepository = classStudentMembershipRepository;
        this.classTeacherAssignmentRepository = classTeacherAssignmentRepository;
        this.institutionRepository = institutionRepository;
        this.schoolClassRepository = schoolClassRepository;
        this.schoolSectionRepository = schoolSectionRepository;
        this.organizationAuthorization = organizationAuthorization;
        this.institutionMembershipRepository = institutionMembershipRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public StudentProfile createFromApprovedRequest(RoleRequest request) {
        Institution institution = request.getInstitution();
        StudentProfile profile = profileRepository.findByInstitution_IdAndStudent_Id(
                        institution.getId(), request.getRequester().getId())
                .orElseGet(() -> profileRepository.saveAndFlush(new StudentProfile(
                        institution,
                        request.getRequester(),
                        generateAdmissionNumber(institution),
                        null,
                        request.getStudentDateOfBirth(),
                        request.getStudentGender(),
                        null)));
        profile.updateDetails(
                request.getStudentDateOfBirth(),
                request.getStudentGender(),
                profile.getCasteCategory(),
                profile.getGeneralRegisterNumber());
        if (request.getGuardianName() != null && request.getGuardianPhone() != null) {
            guardianRepository.deleteByStudentProfile_Id(profile.getId());
            guardianRepository.save(new StudentGuardian(
                    profile,
                    request.getGuardianName(),
                    request.getGuardianRelationship(),
                    request.getGuardianPhone(),
                    request.getGuardianEmail(),
                    true));
        }
        return profile;
    }

    @Transactional
    public StudentProfile createImported(
            Institution institution,
            com.classpilot.shared.identity.domain.model.User student,
            String generalRegisterNumber,
            LocalDate dateOfBirth,
            String gender,
            String casteCategory,
            GuardianInput guardian,
            AddressInput address) {
        StudentProfile profile = profileRepository.saveAndFlush(new StudentProfile(
                institution,
                student,
                generateAdmissionNumber(institution),
                generalRegisterNumber,
                dateOfBirth,
                gender,
                casteCategory));
        guardianRepository.save(new StudentGuardian(
                profile,
                guardian.name(),
                guardian.relationship(),
                guardian.phone(),
                guardian.email(),
                true));
        if (address != null && !blank(address.line1())) {
            addressRepository.save(new StudentAddress(
                    profile,
                    address.type(),
                    address.line1(),
                    address.line2(),
                    address.city(),
                    address.stateOrProvince(),
                    address.postalCode(),
                    address.countryCode(),
                    true));
        }
        return profile;
    }

    @Transactional(readOnly = true)
    public List<StudentDetails> list(String institutionId) {
        requireManager(institutionId);
        return profileRepository.findByInstitution_IdOrderByStudent_DisplayName(institutionId)
                .stream()
                .map(this::toDetails)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<StudentRosterEntry> listRoster(String institutionId) {
        requireActiveInstitution(institutionId);
        boolean canManageInstitution = organizationAuthorization.canManageInstitutionClasses(institutionId);
        Set<String> visibleClassIds;
        if (canManageInstitution) {
            visibleClassIds = null;
        } else {
            User teacher = requireActiveTeacherMembership(institutionId);
            visibleClassIds = classTeacherAssignmentRepository
                    .findByTeacher_IdAndSchoolClass_Institution_IdAndStatus(
                            teacher.getId(), institutionId, "ACTIVE")
                    .stream()
                    .filter(assignment -> "ACTIVE".equals(assignment.getSchoolClass().getStatus()))
                    .map(assignment -> assignment.getSchoolClass().getId())
                    .collect(Collectors.toSet());
        }
        Map<String, StudentProfile> profilesByStudentId = profileRepository
                .findByInstitution_IdOrderByStudent_DisplayName(institutionId)
                .stream()
                .collect(Collectors.toMap(profile -> profile.getStudent().getId(), Function.identity()));
        Map<String, InstitutionMembership> studentMemberships = institutionMembershipRepository
                .findByInstitutionIdAndStatusAndRoleOrderByUser_DisplayName(institutionId, "ACTIVE", "STUDENT")
                .stream()
                .collect(Collectors.toMap(membership -> membership.getUser().getId(), Function.identity()));
        if (canManageInstitution) {
            return studentMemberships.values().stream()
                    .map(membership -> toRosterEntry(
                            membership, profilesByStudentId.get(membership.getUser().getId()), null))
                    .toList();
        }
        return visibleClassIds.stream()
                .flatMap(classId -> classStudentMembershipRepository
                        .findBySchoolClass_IdAndStatus(classId, "ACTIVE").stream())
                .filter(classMembership -> studentMemberships.containsKey(classMembership.getStudent().getId()))
                .collect(Collectors.toMap(
                        classMembership -> classMembership.getStudent().getId(),
                        classMembership -> studentMemberships.get(classMembership.getStudent().getId()),
                        (first, ignored) -> first))
                .values().stream()
                .map(membership -> toRosterEntry(
                        membership,
                        profilesByStudentId.get(membership.getUser().getId()),
                        visibleClassIds))
                .toList();
    }

    @Transactional
    public StudentDetails update(String institutionId, String profileId, UpdateStudent command) {
        requireManager(institutionId);
        StudentProfile profile = profileRepository.findByIdAndInstitution_Id(profileId, institutionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student profile not found"));
        if (profile.getVersion() == null || !profile.getVersion().equals(command.expectedVersion())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Student record changed; refresh and try again");
        }
        validateOptionalDate(command.dateOfBirth());
        String previousRegisterNumber = profile.getGeneralRegisterNumber();
        String nextRegisterNumber = command.generalRegisterNumber();
        if (nextRegisterNumber != null && !nextRegisterNumber.isBlank()
                && !nextRegisterNumber.equals(previousRegisterNumber)
                && profileRepository.existsByInstitution_IdAndGeneralRegisterNumberIgnoreCase(
                        institutionId, nextRegisterNumber)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "General register number is already in use");
        }
        profile.updateDetails(
                command.dateOfBirth(),
                command.gender(),
                command.casteCategory(),
                command.generalRegisterNumber());
        profileRepository.saveAndFlush(profile);
        guardianRepository.deleteByStudentProfile_Id(profileId);
        addressRepository.deleteByStudentProfile_Id(profileId);
        validateContacts(command.guardians(), command.addresses());
        command.guardians().forEach(contact -> guardianRepository.save(new StudentGuardian(
                profile,
                contact.name(),
                contact.relationship(),
                contact.phone(),
                contact.email(),
                contact.primaryContact())));
        command.addresses().forEach(address -> addressRepository.save(new StudentAddress(
                profile,
                address.type(),
                address.line1(),
                address.line2(),
                address.city(),
                address.stateOrProvince(),
                address.postalCode(),
                address.countryCode(),
                address.primaryAddress())));
        updatePlacement(institutionId, profile, command.classId(), command.sectionId());
        return toDetails(profile);
    }

    private void updatePlacement(String institutionId, StudentProfile profile, String classId, String sectionId) {
        if ((classId == null || classId.isBlank()) && (sectionId == null || sectionId.isBlank())) {
            var current = classStudentMembershipRepository
                    .findByStudent_IdAndSchoolClass_Institution_IdAndStatus(
                            profile.getStudent().getId(), institutionId, "ACTIVE");
            current.forEach(ClassStudentMembership::revoke);
            classStudentMembershipRepository.saveAll(current);
            return;
        }
        if (classId == null || classId.isBlank() || sectionId == null || sectionId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Class and division must both be selected");
        }
        SchoolClass schoolClass = schoolClassRepository.findByIdAndStatus(classId, "ACTIVE")
                .filter(candidate -> candidate.getInstitution().getId().equals(institutionId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Class is outside this institution"));
        SchoolSection section = schoolSectionRepository.findByIdAndStatus(sectionId, "ACTIVE")
                .filter(candidate -> candidate.getSchoolClass().getId().equals(classId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Division is outside this class"));
        var memberships = classStudentMembershipRepository
                .findByStudent_IdAndSchoolClass_Institution_IdAndStatus(
                        profile.getStudent().getId(), institutionId, "ACTIVE");
        ClassStudentMembership membership;
        if (memberships.isEmpty()) {
            var existing = classStudentMembershipRepository.findByStudent_IdAndSchoolClass_Institution_Id(
                    profile.getStudent().getId(), institutionId);
            if (existing.isEmpty()) {
                membership = new ClassStudentMembership(schoolClass, section, profile.getStudent());
            } else {
                membership = existing.get(0);
                membership.reassign(schoolClass, section);
                membership.activate();
                existing.stream().skip(1).forEach(ClassStudentMembership::revoke);
                classStudentMembershipRepository.saveAll(existing);
            }
        } else {
            membership = memberships.get(0);
            memberships.stream().skip(1).forEach(ClassStudentMembership::revoke);
            classStudentMembershipRepository.saveAll(memberships);
            membership.reassign(schoolClass, section);
            membership.activate();
        }
        classStudentMembershipRepository.save(membership);
    }

    private StudentDetails toDetails(StudentProfile profile) {
        List<ClassPlacement> placements = classStudentMembershipRepository
                .findByStudent_IdAndSchoolClass_Institution_IdAndStatus(
                        profile.getStudent().getId(), profile.getInstitution().getId(), "ACTIVE")
                .stream()
                .map(membership -> new ClassPlacement(
                        membership.getSchoolClass().getId(),
                        membership.getSchoolClass().getName(),
                        membership.getSection() == null ? null : membership.getSection().getId(),
                        membership.getSection() == null ? null : membership.getSection().getName()))
                .toList();
        List<GuardianDetails> guardians = guardianRepository
                .findByStudentProfile_IdOrderByPrimaryContactDescName(profile.getId())
                .stream()
                .map(guardian -> new GuardianDetails(
                        guardian.getId(),
                        guardian.getName(),
                        guardian.getRelationship(),
                        guardian.getPhone(),
                        guardian.getEmail(),
                        guardian.isPrimaryContact()))
                .toList();
        List<AddressDetails> addresses = addressRepository
                .findByStudentProfile_IdOrderByPrimaryAddressDescAddressType(profile.getId())
                .stream()
                .map(address -> new AddressDetails(
                        address.getId(),
                        address.getAddressType(),
                        address.getLine1(),
                        address.getLine2(),
                        address.getCity(),
                        address.getStateOrProvince(),
                        address.getPostalCode(),
                        address.getCountryCode(),
                        address.isPrimaryAddress()))
                .toList();
        return new StudentDetails(
                profile.getId(),
                profile.getStudent().getId(),
                profile.getStudent().getUsername(),
                profile.getStudent().getDisplayName(),
                profile.getStudent().getEmail(),
                profile.getInstitution().getId(),
                profile.getAdmissionNumber(),
                profile.getGeneralRegisterNumber(),
                profile.getDateOfBirth(),
                profile.getGender(),
                profile.getCasteCategory(),
                profile.getVersion(),
                placements,
                guardians,
                addresses);
    }

    private StudentRosterEntry toRosterEntry(
            InstitutionMembership membership,
            StudentProfile profile,
            Set<String> visibleClassIds) {
        String studentId = membership.getUser().getId();
        List<ClassPlacement> placements = classStudentMembershipRepository
                .findByStudent_IdAndSchoolClass_Institution_IdAndStatus(
                        studentId, membership.getInstitution().getId(), "ACTIVE")
                .stream()
                .filter(classMembership -> visibleClassIds == null
                        || visibleClassIds.contains(classMembership.getSchoolClass().getId()))
                .map(classMembership -> new ClassPlacement(
                        classMembership.getSchoolClass().getId(),
                        classMembership.getSchoolClass().getName(),
                        classMembership.getSection() == null ? null : classMembership.getSection().getId(),
                        classMembership.getSection() == null ? null : classMembership.getSection().getName()))
                .toList();
        return new StudentRosterEntry(
                studentId,
                profile == null ? null : profile.getId(),
                membership.getUser().getDisplayName(),
                profile == null ? null : profile.getAdmissionNumber(),
                profile == null ? null : profile.getGeneralRegisterNumber(),
                placements);
    }

    private String generateAdmissionNumber(Institution institution) {
        String prefix = institution.getCode().trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "-");
        for (int attempt = 0; attempt < 5; attempt++) {
            String value = prefix + "-" + LocalDate.now().getYear() + "-"
                    + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
            if (!profileRepository.existsByInstitution_IdAndAdmissionNumber(institution.getId(), value)) {
                return value;
            }
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Unable to allocate an admission number");
    }

    private void validateContacts(List<GuardianInput> guardians, List<AddressInput> addresses) {
        if (guardians == null || addresses == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Guardian and address lists are required");
        }
        if (guardians.stream().filter(GuardianInput::primaryContact).count() > 1
                || addresses.stream().filter(AddressInput::primaryAddress).count() > 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only one primary guardian/address is allowed");
        }
        if (guardians.stream().anyMatch(contact -> blank(contact.name()) || blank(contact.relationship())
                || blank(contact.phone()) || !contact.phone().trim().matches("^[+0-9() .-]{7,30}$"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Guardian name, relationship, and valid phone are required");
        }
        if (addresses.stream().anyMatch(address -> blank(address.type()) || blank(address.line1())
                || blank(address.city()) || blank(address.stateOrProvince())
                || blank(address.postalCode()) || address.countryCode() == null
                || !address.countryCode().trim().matches("^[A-Za-z]{2}$"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Address fields and a two-letter country code are required");
        }
    }

    private void validateOptionalDate(LocalDate date) {
        if (date != null && date.isAfter(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Date of birth cannot be in the future");
        }
    }

    private void requireManager(String institutionId) {
        if (!organizationAuthorization.canManageInstitutionClasses(institutionId)) {
            throw new AccessDeniedException("Administrator access to this institution is required");
        }
        requireActiveInstitution(institutionId);
    }

    private void requireActiveInstitution(String institutionId) {
        if (institutionRepository.findById(institutionId)
                .filter(institution -> "ACTIVE".equals(institution.getStatus().name())
                        && "ACTIVE".equals(institution.getOrganization().getStatus().name()))
                .isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Institution not found");
        }
    }

    private User requireActiveTeacherMembership(String institutionId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .noneMatch("ROLE_TEACHER"::equals)) {
            throw new AccessDeniedException("Teacher or administrator access is required to view the roster");
        }
        var teacher = userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("Teacher account is unavailable"));
        boolean activeTeacher = institutionMembershipRepository
                .findByInstitutionIdAndUserId(institutionId, teacher.getId())
                .filter(membership -> "ACTIVE".equals(membership.getStatus())
                        && "TEACHER".equals(membership.getRole()))
                .isPresent();
        if (!activeTeacher) {
            throw new AccessDeniedException("Teacher access to this institution is required");
        }
        return teacher;
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    public record UpdateStudent(
            Long expectedVersion,
            String generalRegisterNumber,
            LocalDate dateOfBirth,
            String gender,
            String casteCategory,
            String classId,
            String sectionId,
            List<GuardianInput> guardians,
            List<AddressInput> addresses) {
    }

    public record GuardianInput(
            String name, String relationship, String phone, String email, boolean primaryContact) {
    }

    public record AddressInput(
            String type,
            String line1,
            String line2,
            String city,
            String stateOrProvince,
            String postalCode,
            String countryCode,
            boolean primaryAddress) {
    }

    public record StudentDetails(
            String profileId,
            String userId,
            String username,
            String name,
            String email,
            String institutionId,
            String admissionNumber,
            String generalRegisterNumber,
            LocalDate dateOfBirth,
            String gender,
            String casteCategory,
            Long version,
            List<ClassPlacement> classPlacements,
            List<GuardianDetails> guardians,
            List<AddressDetails> addresses) {
    }

    public record StudentRosterEntry(
            String studentId,
            String profileId,
            String name,
            String admissionNumber,
            String generalRegisterNumber,
            List<ClassPlacement> classPlacements) {
    }

    public record ClassPlacement(String classId, String className, String sectionId, String sectionName) {
    }

    public record GuardianDetails(
            String id, String name, String relationship, String phone, String email, boolean primaryContact) {
    }

    public record AddressDetails(
            String id,
            String type,
            String line1,
            String line2,
            String city,
            String stateOrProvince,
            String postalCode,
            String countryCode,
            boolean primaryAddress) {
    }
}
