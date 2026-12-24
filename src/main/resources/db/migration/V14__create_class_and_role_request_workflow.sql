CREATE TABLE school_classes (
    id VARCHAR(36) NOT NULL,
    institution_id VARCHAR(36) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL,
    name VARCHAR(120) NOT NULL,
    code VARCHAR(50) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT pk_school_classes PRIMARY KEY (id),
    CONSTRAINT fk_school_classes_institution FOREIGN KEY (institution_id) REFERENCES institutions (id) ON DELETE CASCADE,
    CONSTRAINT uk_school_classes_institution_code UNIQUE (institution_id, code),
    CONSTRAINT chk_school_classes_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    KEY idx_school_classes_institution_status (institution_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE class_teacher_assignments (
    id VARCHAR(36) NOT NULL,
    class_id VARCHAR(36) NOT NULL,
    teacher_user_id VARCHAR(36) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_class_teacher_assignments PRIMARY KEY (id),
    CONSTRAINT fk_class_teacher_assignments_class FOREIGN KEY (class_id) REFERENCES school_classes (id) ON DELETE CASCADE,
    CONSTRAINT fk_class_teacher_assignments_teacher FOREIGN KEY (teacher_user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uk_class_teacher_assignments_class_teacher UNIQUE (class_id, teacher_user_id),
    CONSTRAINT chk_class_teacher_assignments_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    KEY idx_class_teacher_assignments_teacher_status (teacher_user_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE class_student_memberships (
    id VARCHAR(36) NOT NULL,
    class_id VARCHAR(36) NOT NULL,
    student_user_id VARCHAR(36) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_class_student_memberships PRIMARY KEY (id),
    CONSTRAINT fk_class_student_memberships_class FOREIGN KEY (class_id) REFERENCES school_classes (id) ON DELETE CASCADE,
    CONSTRAINT fk_class_student_memberships_student FOREIGN KEY (student_user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uk_class_student_memberships_class_student UNIQUE (class_id, student_user_id),
    CONSTRAINT chk_class_student_memberships_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    KEY idx_class_student_memberships_student_status (student_user_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE role_requests (
    id VARCHAR(36) NOT NULL,
    requester_user_id VARCHAR(36) NOT NULL,
    organization_id VARCHAR(36) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL,
    institution_id VARCHAR(36) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL,
    class_id VARCHAR(36) NULL,
    requested_role VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    open_key VARCHAR(255) NULL,
    last_reviewer_user_id VARCHAR(36) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    resolved_at TIMESTAMP(6) NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT pk_role_requests PRIMARY KEY (id),
    CONSTRAINT fk_role_requests_requester FOREIGN KEY (requester_user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_role_requests_organization FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE CASCADE,
    CONSTRAINT fk_role_requests_institution FOREIGN KEY (institution_id) REFERENCES institutions (id) ON DELETE SET NULL,
    CONSTRAINT fk_role_requests_class FOREIGN KEY (class_id) REFERENCES school_classes (id) ON DELETE SET NULL,
    CONSTRAINT fk_role_requests_reviewer FOREIGN KEY (last_reviewer_user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_role_requests_role CHECK (
        requested_role IN ('ORGANIZATION_ADMIN', 'INSTITUTION_ADMIN', 'TEACHER', 'STUDENT', 'PARENT')),
    CONSTRAINT chk_role_requests_status CHECK (status IN ('PENDING', 'NEEDS_INFORMATION', 'APPROVED', 'DECLINED')),
    CONSTRAINT uk_role_requests_open_key UNIQUE (open_key),
    KEY idx_role_requests_requester_created (requester_user_id, created_at),
    KEY idx_role_requests_org_status (organization_id, status),
    KEY idx_role_requests_class_status (class_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE role_request_messages (
    id VARCHAR(36) NOT NULL,
    role_request_id VARCHAR(36) NOT NULL,
    author_user_id VARCHAR(36) NULL,
    author_name VARCHAR(80) NOT NULL,
    message VARCHAR(2000) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_role_request_messages PRIMARY KEY (id),
    CONSTRAINT fk_role_request_messages_request FOREIGN KEY (role_request_id) REFERENCES role_requests (id) ON DELETE CASCADE,
    CONSTRAINT fk_role_request_messages_author FOREIGN KEY (author_user_id) REFERENCES users (id) ON DELETE SET NULL,
    KEY idx_role_request_messages_request_created (role_request_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
