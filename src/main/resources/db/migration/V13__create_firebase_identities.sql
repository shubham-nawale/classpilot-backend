CREATE TABLE firebase_identities (
    firebase_uid VARCHAR(128) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    provider_id VARCHAR(32) NOT NULL,
    CONSTRAINT pk_firebase_identities PRIMARY KEY (firebase_uid),
    CONSTRAINT uk_firebase_identities_user UNIQUE (user_id),
    CONSTRAINT fk_firebase_identities_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
