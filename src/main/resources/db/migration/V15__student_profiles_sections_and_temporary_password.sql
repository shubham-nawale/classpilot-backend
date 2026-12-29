ALTER TABLE users
    ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE school_sections (
    id VARCHAR(36) NOT NULL,
    class_id VARCHAR(36) NOT NULL,
    name VARCHAR(80) NOT NULL,
    code VARCHAR(30) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT pk_school_sections PRIMARY KEY (id),
    CONSTRAINT fk_school_sections_class FOREIGN KEY (class_id) REFERENCES school_classes (id) ON DELETE CASCADE,
    CONSTRAINT uk_school_sections_class_code UNIQUE (class_id, code),
    CONSTRAINT chk_school_sections_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    KEY idx_school_sections_class_status (class_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE class_student_memberships
    ADD COLUMN section_id VARCHAR(36) NULL,
    ADD CONSTRAINT fk_class_student_memberships_section
        FOREIGN KEY (section_id) REFERENCES school_sections (id) ON DELETE SET NULL,
    ADD KEY idx_class_student_memberships_section_status (section_id, status);

ALTER TABLE role_requests
    ADD COLUMN section_id VARCHAR(36) NULL,
    ADD COLUMN student_date_of_birth DATE NULL,
    ADD COLUMN student_gender VARCHAR(30) NULL,
    ADD COLUMN guardian_name VARCHAR(150) NULL,
    ADD COLUMN guardian_relationship VARCHAR(40) NULL,
    ADD COLUMN guardian_phone VARCHAR(30) NULL,
    ADD COLUMN guardian_email VARCHAR(254) NULL,
    ADD CONSTRAINT fk_role_requests_section
        FOREIGN KEY (section_id) REFERENCES school_sections (id) ON DELETE SET NULL,
    ADD KEY idx_role_requests_section_status (section_id, status);

CREATE TABLE student_profiles (
    id VARCHAR(36) NOT NULL,
    institution_id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    admission_number VARCHAR(80) NOT NULL,
    general_register_number VARCHAR(80) NULL,
    date_of_birth DATE NULL,
    gender VARCHAR(30) NULL,
    caste_category VARCHAR(80) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT pk_student_profiles PRIMARY KEY (id),
    CONSTRAINT fk_student_profiles_institution FOREIGN KEY (institution_id) REFERENCES institutions (id) ON DELETE CASCADE,
    CONSTRAINT fk_student_profiles_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uk_student_profiles_institution_user UNIQUE (institution_id, user_id),
    CONSTRAINT uk_student_profiles_institution_admission UNIQUE (institution_id, admission_number),
    CONSTRAINT uk_student_profiles_institution_grn UNIQUE (institution_id, general_register_number),
    KEY idx_student_profiles_institution_name (institution_id, user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE student_guardians (
    id VARCHAR(36) NOT NULL,
    student_profile_id VARCHAR(36) NOT NULL,
    name VARCHAR(150) NOT NULL,
    relationship VARCHAR(40) NOT NULL,
    phone VARCHAR(30) NOT NULL,
    email VARCHAR(254) NULL,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_student_guardians PRIMARY KEY (id),
    CONSTRAINT fk_student_guardians_profile FOREIGN KEY (student_profile_id) REFERENCES student_profiles (id) ON DELETE CASCADE,
    KEY idx_student_guardians_profile_primary (student_profile_id, is_primary)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE student_addresses (
    id VARCHAR(36) NOT NULL,
    student_profile_id VARCHAR(36) NOT NULL,
    address_type VARCHAR(30) NOT NULL,
    line1 VARCHAR(200) NOT NULL,
    line2 VARCHAR(200) NULL,
    city VARCHAR(100) NOT NULL,
    state_or_province VARCHAR(100) NOT NULL,
    postal_code VARCHAR(20) NOT NULL,
    country_code CHAR(2) NOT NULL,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_student_addresses PRIMARY KEY (id),
    CONSTRAINT fk_student_addresses_profile FOREIGN KEY (student_profile_id) REFERENCES student_profiles (id) ON DELETE CASCADE,
    KEY idx_student_addresses_profile_primary (student_profile_id, is_primary)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
