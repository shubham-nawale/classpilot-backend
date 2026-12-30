ALTER TABLE institutions
    ADD CONSTRAINT chk_institutions_type
        CHECK (institution_type IN ('SCHOOL', 'COACHING', 'OTHER')),
    ADD CONSTRAINT chk_institutions_status
        CHECK (status IN ('ACTIVE', 'SUSPENDED', 'INACTIVE'));
