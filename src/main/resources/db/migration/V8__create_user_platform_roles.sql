CREATE TABLE user_platform_roles (
    user_id VARCHAR(36) NOT NULL,
    platform_role_id VARCHAR(36) NOT NULL,
    assigned_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_user_platform_roles PRIMARY KEY (user_id, platform_role_id),
    CONSTRAINT fk_user_platform_roles_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_user_platform_roles_role FOREIGN KEY (platform_role_id) REFERENCES platform_roles (id) ON DELETE RESTRICT,
    KEY idx_user_platform_roles_role (platform_role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
