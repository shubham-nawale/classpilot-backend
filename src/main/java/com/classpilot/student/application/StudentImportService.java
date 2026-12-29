package com.classpilot.student.application;

import com.classpilot.organization.domain.model.Institution;
import com.classpilot.organization.domain.model.SchoolClass;
import com.classpilot.organization.domain.model.SchoolSection;
import com.classpilot.organization.domain.repository.InstitutionRepository;
import com.classpilot.organization.domain.repository.SchoolClassRepository;
import com.classpilot.organization.domain.repository.SchoolSectionRepository;
import com.classpilot.shared.identity.domain.model.ClassStudentMembership;
import com.classpilot.shared.identity.domain.model.InstitutionMembership;
import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.domain.model.UserCredential;
import com.classpilot.shared.identity.infrastructure.persistence.repository.ClassStudentMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.InstitutionMembershipRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserCredentialRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import com.classpilot.shared.security.OrganizationAuthorization;
import com.classpilot.shared.security.SecurityProperties;
import com.classpilot.student.domain.model.StudentProfile;
import com.classpilot.student.infrastructure.StudentGuardianRepository;
import com.classpilot.student.infrastructure.StudentProfileRepository;
import java.io.IOException;
import java.io.InputStream;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StudentImportService {

    private static final int MAX_FILE_BYTES = 10 * 1024 * 1024;
    private static final int MAX_IMPORT_ROWS = 1000;
    private static final String TEMP_PASSWORD_CHARS =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%";
    private static final Set<String> REQUIRED_HEADERS = Set.of(
            "student name", "class code", "division code", "date of birth",
            "guardian name", "guardian relationship", "guardian phone");

    private final InstitutionRepository institutionRepository;
    private final SchoolClassRepository schoolClassRepository;
    private final SchoolSectionRepository schoolSectionRepository;
    private final UserRepository userRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final InstitutionMembershipRepository institutionMembershipRepository;
    private final ClassStudentMembershipRepository classStudentMembershipRepository;
    private final StudentGuardianRepository studentGuardianRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final StudentProfileService studentProfileService;
    private final OrganizationAuthorization organizationAuthorization;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom secureRandom = new SecureRandom();

    public StudentImportService(
            InstitutionRepository institutionRepository,
            SchoolClassRepository schoolClassRepository,
            SchoolSectionRepository schoolSectionRepository,
            UserRepository userRepository,
            UserCredentialRepository userCredentialRepository,
            InstitutionMembershipRepository institutionMembershipRepository,
            ClassStudentMembershipRepository classStudentMembershipRepository,
            StudentGuardianRepository studentGuardianRepository,
            StudentProfileRepository studentProfileRepository,
            StudentProfileService studentProfileService,
            OrganizationAuthorization organizationAuthorization,
            PasswordEncoder passwordEncoder) {
        this.institutionRepository = institutionRepository;
        this.schoolClassRepository = schoolClassRepository;
        this.schoolSectionRepository = schoolSectionRepository;
        this.userRepository = userRepository;
        this.userCredentialRepository = userCredentialRepository;
        this.institutionMembershipRepository = institutionMembershipRepository;
        this.classStudentMembershipRepository = classStudentMembershipRepository;
        this.studentGuardianRepository = studentGuardianRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.studentProfileService = studentProfileService;
        this.organizationAuthorization = organizationAuthorization;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public ImportPreview preview(String institutionId, MultipartFile file) {
        Institution institution = activeInstitution(institutionId);
        requireImportPermission(institutionId);
        ParsedWorkbook workbook = parseWorkbook(institution, file);
        List<PreviewRow> rows = workbook.rows().stream()
                .map(row -> new PreviewRow(row.rowNumber(), row.studentName(), row.classCode(), row.divisionCode(),
                        row.errors().isEmpty(), row.errors()))
                .toList();
        return new ImportPreview(institutionId, rows.size(), rows.stream().filter(PreviewRow::valid).count(),
                rows.stream().filter(row -> !row.valid()).count(), rows);
    }

    @Transactional
    public ImportResult importStudents(String institutionId, MultipartFile file) {
        Institution institution = activeInstitution(institutionId);
        requireImportPermission(institutionId);
        ParsedWorkbook workbook = parseWorkbook(institution, file);
        List<PreviewRow> rowErrors = workbook.rows().stream()
                .filter(row -> !row.errors().isEmpty())
                .map(row -> new PreviewRow(row.rowNumber(), row.studentName(), row.classCode(), row.divisionCode(),
                        false, row.errors()))
                .toList();
        if (!rowErrors.isEmpty()) {
            List<String> details = rowErrors.stream()
                    .flatMap(row -> row.errors().stream().map(error -> "Row " + row.rowNumber() + ": " + error))
                    .limit(20)
                    .toList();
            long errorCount = rowErrors.stream().mapToLong(row -> row.errors().size()).sum();
            String message = "Import contains invalid rows: " + String.join("; ", details);
            if (errorCount > details.size()) {
                message += "; and " + (errorCount - details.size()) + " more error(s).";
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, message);
        }

        List<ImportedStudent> created = new ArrayList<>();
        for (ImportRow row : workbook.rows()) {
            String username = generateUsername(row.studentName());
            String temporaryPassword = generateTemporaryPassword();
            User student = new User(username, row.email(), row.studentName());
            student.requirePasswordChange();
            student = userRepository.saveAndFlush(student);
            userCredentialRepository.save(new UserCredential(student, passwordEncoder.encode(temporaryPassword)));
            institutionMembershipRepository.save(new InstitutionMembership(institution, student, "STUDENT"));
            StudentProfile profile = studentProfileService.createImported(
                    institution,
                    student,
                    row.generalRegisterNumber(),
                    row.dateOfBirth(),
                    row.gender(),
                    row.casteCategory(),
                    new StudentProfileService.GuardianInput(
                            row.guardianName(), row.guardianRelationship(), row.guardianPhone(),
                            row.guardianEmail(), true),
                    row.address());
            classStudentMembershipRepository.save(
                    new ClassStudentMembership(row.schoolClass(), row.section(), student));
            created.add(new ImportedStudent(
                    row.rowNumber(),
                    row.studentName(),
                    username,
                    temporaryPassword,
                    profile.getAdmissionNumber(),
                    profile.getGeneralRegisterNumber(),
                    row.schoolClass().getName(),
                    row.section().getName()));
        }
        return new ImportResult(institutionId, created.size(), created);
    }

    private ParsedWorkbook parseWorkbook(Institution institution, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an .xlsx workbook to import");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Excel workbook must not exceed 10 MB");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only .xlsx workbooks are supported");
        }
        try (InputStream input = file.getInputStream(); Workbook workbook = WorkbookFactory.create(input)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Workbook has no sheets");
            }
            Sheet sheet = workbook.getSheetAt(0);
            Row header = sheet.getRow(sheet.getFirstRowNum());
            if (header == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Workbook is missing its header row");
            }
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            Map<String, Integer> columns = headerColumns(header, formatter);
            if (!columns.keySet().containsAll(REQUIRED_HEADERS)) {
                Set<String> missing = new HashSet<>(REQUIRED_HEADERS);
                missing.removeAll(columns.keySet());
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing required columns: " + missing);
            }
            List<ImportRow> rows = new ArrayList<>();
            Set<String> seenEmails = new HashSet<>();
            Set<String> seenRegisterNumbers = new HashSet<>();
            Map<String, Integer> seenStudentIdentities = new java.util.HashMap<>();
            Map<String, Integer> seenStudentGuardianIdentities = new java.util.HashMap<>();
            for (int index = header.getRowNum() + 1; index <= sheet.getLastRowNum(); index++) {
                Row row = sheet.getRow(index);
                if (row == null || isBlankRow(row, formatter)) continue;
                if (rows.size() >= MAX_IMPORT_ROWS) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A workbook can contain at most 1000 students");
                }
                rows.add(parseRow(
                        institution,
                        row,
                        columns,
                        formatter,
                        seenEmails,
                        seenRegisterNumbers,
                        seenStudentIdentities,
                        seenStudentGuardianIdentities));
            }
            if (rows.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Workbook contains no student rows");
            }
            return new ParsedWorkbook(rows);
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to read the Excel workbook", exception);
        }
    }

    private ImportRow parseRow(
            Institution institution,
            Row row,
            Map<String, Integer> columns,
            DataFormatter formatter,
            Set<String> seenEmails,
            Set<String> seenRegisterNumbers,
            Map<String, Integer> seenStudentIdentities,
            Map<String, Integer> seenStudentGuardianIdentities) {
        int rowNumber = row.getRowNum() + 1;
        String studentName = value(row, columns, "student name", formatter).replaceAll("\\s+", " ");
        String email = optional(value(row, columns, "email", formatter));
        String classCode = value(row, columns, "class code", formatter).toUpperCase(Locale.ROOT);
        String divisionCode = value(row, columns, "division code", formatter).toUpperCase(Locale.ROOT);
        LocalDate dateOfBirth = parseDate(row, columns.get("date of birth"), formatter);
        String guardianName = value(row, columns, "guardian name", formatter);
        String guardianRelationship = value(row, columns, "guardian relationship", formatter);
        String guardianPhone = value(row, columns, "guardian phone", formatter);
        String guardianEmail = optional(value(row, columns, "guardian email", formatter));
        String generalRegisterNumber = optional(value(row, columns, "general register number", formatter));
        String gender = optional(value(row, columns, "gender", formatter));
        String casteCategory = optional(value(row, columns, "caste category", formatter));
        String line1 = optional(value(row, columns, "address line 1", formatter));
        String line2 = optional(value(row, columns, "address line 2", formatter));
        String city = optional(value(row, columns, "city", formatter));
        String state = optional(value(row, columns, "state", formatter));
        String postalCode = optional(value(row, columns, "postal code", formatter));
        String countryCode = optional(value(row, columns, "country code", formatter));
        List<String> errors = new ArrayList<>();

        if (studentName.isBlank() || studentName.length() > 150) errors.add("Student name is required (max 150 characters).");
        if (dateOfBirth == null || dateOfBirth.isAfter(LocalDate.now())) errors.add("Date of birth must be a valid past date in yyyy-MM-dd format.");
        if (guardianName.isBlank() || guardianName.length() > 150) errors.add("Guardian name is required (max 150 characters).");
        if (guardianRelationship.isBlank() || guardianRelationship.length() > 40) errors.add("Guardian relationship is required (max 40 characters).");
        if (!guardianPhone.matches("^[+0-9() .-]{7,30}$")) errors.add("Guardian phone must be a valid phone number.");
        if (guardianEmail != null && !validEmail(guardianEmail)) errors.add("Guardian email is invalid.");
        if (email != null && !validEmail(email)) errors.add("Student email is invalid.");
        if (gender != null && gender.length() > 30) errors.add("Gender must not exceed 30 characters.");
        if (casteCategory != null && casteCategory.length() > 80) errors.add("Caste category must not exceed 80 characters.");
        if (generalRegisterNumber != null && generalRegisterNumber.length() > 80) errors.add("General register number must not exceed 80 characters.");
        if (email != null) {
            String normalizedEmail = email.toLowerCase(Locale.ROOT);
            if (!seenEmails.add(normalizedEmail) || userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
                errors.add("Student email is already used in this file or by an existing account.");
            }
        }
        if (generalRegisterNumber != null) {
            if (!seenRegisterNumbers.add(generalRegisterNumber.toLowerCase(Locale.ROOT))
                    || studentProfileRepository.existsByInstitution_IdAndGeneralRegisterNumberIgnoreCase(
                            institution.getId(), generalRegisterNumber)) {
                errors.add("General register number is duplicated in this file or institution.");
            }
        }
        if (!studentName.isBlank() && dateOfBirth != null) {
            String studentIdentity = normalizeStudentName(studentName) + "|" + dateOfBirth;
            Integer duplicateRow = seenStudentIdentities.putIfAbsent(studentIdentity, rowNumber);
            if (duplicateRow != null) {
                errors.add("Possible duplicate student: the name and date of birth match row "
                        + duplicateRow + " in this workbook.");
            } else if (studentProfileRepository
                    .existsByInstitution_IdAndStudent_DisplayNameIgnoreCaseAndDateOfBirth(
                            institution.getId(), studentName.trim(), dateOfBirth)) {
                errors.add("Possible duplicate student: a profile with this name and date of birth already exists in this institution.");
            } else {
                String normalizedGuardianPhone = guardianPhone.replaceAll("[^0-9]", "");
                String guardianIdentity = normalizeStudentName(studentName) + "|" + normalizedGuardianPhone;
                Integer duplicateGuardianRow = normalizedGuardianPhone.length() >= 7
                        ? seenStudentGuardianIdentities.putIfAbsent(guardianIdentity, rowNumber)
                        : null;
                if (duplicateGuardianRow != null) {
                    errors.add("Possible duplicate student: the name and guardian phone match row "
                            + duplicateGuardianRow + " in this workbook.");
                } else if (normalizedGuardianPhone.length() >= 7
                        && studentGuardianRepository.findPhonesByInstitutionAndStudentName(
                                        institution.getId(), studentName.trim()).stream()
                                .filter(existingPhone -> existingPhone != null)
                                .map(phone -> phone.replaceAll("[^0-9]", ""))
                                .anyMatch(normalizedGuardianPhone::equals)) {
                    errors.add("Possible duplicate student: a profile with this name and guardian phone already exists in this institution.");
                }
            }
        }

        SchoolClass schoolClass = schoolClassRepository
                .findByInstitution_IdAndCodeIgnoreCase(institution.getId(), classCode)
                .orElse(null);
        SchoolSection section = schoolClass == null ? null
                : schoolSectionRepository.findBySchoolClass_IdAndCodeIgnoreCase(schoolClass.getId(), divisionCode)
                        .orElse(null);
        if (schoolClass == null) errors.add("Class code does not exist in this institution.");
        else if (section == null) errors.add("Division code does not exist in this class.");

        boolean hasAddress = line1 != null || line2 != null || city != null || state != null || postalCode != null;
        StudentProfileService.AddressInput address = null;
        if (hasAddress) {
            if (line1 == null || city == null || state == null || postalCode == null
                    || countryCode == null || !countryCode.matches("(?i)^[A-Z]{2}$")) {
                errors.add("If any address field is provided, address line 1, city, state, postal code, and 2-letter country code are required.");
            } else {
                address = new StudentProfileService.AddressInput(
                        "HOME", line1, line2, city, state, postalCode, countryCode, true);
            }
        }

        return new ImportRow(
                rowNumber,
                studentName,
                email,
                classCode,
                divisionCode,
                dateOfBirth,
                optional(gender),
                optional(casteCategory),
                optional(generalRegisterNumber),
                guardianName,
                guardianRelationship,
                guardianPhone,
                guardianEmail,
                address,
                schoolClass,
                section,
                errors);
    }

    private Map<String, Integer> headerColumns(Row header, DataFormatter formatter) {
        Map<String, Integer> columns = new java.util.HashMap<>();
        for (Cell cell : header) {
            String key = formatter.formatCellValue(cell).trim().toLowerCase(Locale.ROOT);
            if (!key.isBlank()) columns.put(key, cell.getColumnIndex());
        }
        return columns;
    }

    private String value(Row row, Map<String, Integer> columns, String name, DataFormatter formatter) {
        Integer index = columns.get(name);
        if (index == null) return "";
        Cell cell = row.getCell(index);
        return cell == null ? "" : formatter.formatCellValue(cell).trim();
    }

    private LocalDate parseDate(Row row, Integer column, DataFormatter formatter) {
        if (column == null || row.getCell(column) == null) return null;
        Cell cell = row.getCell(column);
        try {
            if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
                return cell.getLocalDateTimeCellValue().toLocalDate();
            }
            return LocalDate.parse(formatter.formatCellValue(cell).trim());
        } catch (DateTimeParseException | IllegalStateException exception) {
            return null;
        }
    }

    private boolean isBlankRow(Row row, DataFormatter formatter) {
        for (Cell cell : row) {
            if (!formatter.formatCellValue(cell).isBlank()) return false;
        }
        return true;
    }

    private Institution activeInstitution(String institutionId) {
        return institutionRepository.findById(institutionId)
                .filter(institution -> "ACTIVE".equals(institution.getStatus().name())
                        && "ACTIVE".equals(institution.getOrganization().getStatus().name()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Institution not found"));
    }

    public byte[] workbookTemplate(String institutionId) {
        activeInstitution(institutionId);
        requireImportPermission(institutionId);
        try (Workbook workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
                java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Students");
            Row header = sheet.createRow(0);
            List<String> headers = List.of(
                    "Student Name", "Email", "Class Code", "Division Code", "Date of Birth",
                    "Gender", "General Register Number", "Caste Category", "Guardian Name",
                    "Guardian Relationship", "Guardian Phone", "Guardian Email", "Address Line 1",
                    "Address Line 2", "City", "State", "Postal Code", "Country Code");
            for (int index = 0; index < headers.size(); index++) {
                header.createCell(index).setCellValue(headers.get(index));
                sheet.setColumnWidth(index, Math.min(60, headers.get(index).length() + 6) * 256);
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to create import template", exception);
        }
    }

    private void requireImportPermission(String institutionId) {
        if (organizationAuthorization.canManageInstitutionClasses(institutionId)) return;
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !hasAuthority(authentication, "ROLE_TEACHER")) {
            throw new AccessDeniedException("Teacher or administrator access is required to import students");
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
    }

    private boolean hasAuthority(Authentication authentication, String role) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(role::equals);
    }

    private boolean validEmail(String email) {
        return email.length() <= 254 && email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    }

    private String normalizeStudentName(String name) {
        return name.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private String generateUsername(String name) {
        String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", ".")
                .replaceAll("^\\.+|\\.+$", "");
        if (base.isBlank()) base = "student";
        base = base.substring(0, Math.min(base.length(), 55));
        String candidate;
        do {
            candidate = base + "." + UUID.randomUUID().toString().substring(0, 8);
        } while (userRepository.existsByUsername(candidate));
        return candidate;
    }

    private String generateTemporaryPassword() {
        StringBuilder password = new StringBuilder(16);
        for (int index = 0; index < 16; index++) {
            password.append(TEMP_PASSWORD_CHARS.charAt(secureRandom.nextInt(TEMP_PASSWORD_CHARS.length())));
        }
        return password.toString();
    }

    private String optional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public record ImportPreview(
            String institutionId, long totalRows, long validRows, long invalidRows, List<PreviewRow> rows) {
    }

    public record PreviewRow(
            int rowNumber, String studentName, String classCode, String divisionCode, boolean valid, List<String> errors) {
    }

    public record ImportResult(String institutionId, int importedCount, List<ImportedStudent> students) {
    }

    public record ImportedStudent(
            int rowNumber,
            String name,
            String username,
            String temporaryPassword,
            String admissionNumber,
            String generalRegisterNumber,
            String className,
            String divisionName) {
    }

    private record ParsedWorkbook(List<ImportRow> rows) {
    }

    private record ImportRow(
            int rowNumber,
            String studentName,
            String email,
            String classCode,
            String divisionCode,
            LocalDate dateOfBirth,
            String gender,
            String casteCategory,
            String generalRegisterNumber,
            String guardianName,
            String guardianRelationship,
            String guardianPhone,
            String guardianEmail,
            StudentProfileService.AddressInput address,
            SchoolClass schoolClass,
            SchoolSection section,
            List<String> errors) {
    }
}
