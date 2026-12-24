CREATE TABLE institution_memberships (
    id VARCHAR(36) NOT NULL,
    institution_id VARCHAR(36) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    role VARCHAR(40) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    joined_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT pk_institution_memberships PRIMARY KEY (id),
    CONSTRAINT fk_inst_memberships_institution FOREIGN KEY (institution_id) REFERENCES institutions (id) ON DELETE CASCADE,
    CONSTRAINT fk_inst_memberships_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uk_inst_memberships_institution_user UNIQUE (institution_id, user_id),
    CONSTRAINT chk_inst_memberships_role CHECK (role IN ('INSTITUTION_ADMIN', 'TEACHER', 'ACCOUNTANT', 'STUDENT', 'PARENT', 'MEMBER')),
    CONSTRAINT chk_inst_memberships_status CHECK (status IN ('ACTIVE', 'INVITED', 'SUSPENDED', 'REMOVED')),
    KEY idx_inst_memberships_user_status (user_id, status),
    KEY idx_inst_memberships_institution_status (institution_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
