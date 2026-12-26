ALTER TABLE class_teacher_assignments
    ADD COLUMN is_class_teacher BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN class_teacher_institution_id VARCHAR(36) NULL,
    ADD COLUMN section_id VARCHAR(36) NULL,
    ADD COLUMN teaching_subject VARCHAR(100) NULL,
    ADD CONSTRAINT fk_class_teacher_assignments_section
        FOREIGN KEY (section_id) REFERENCES school_sections (id),
    ADD CONSTRAINT uk_class_teacher_assignments_teacher_institution_designation
        UNIQUE (teacher_user_id, class_teacher_institution_id);
