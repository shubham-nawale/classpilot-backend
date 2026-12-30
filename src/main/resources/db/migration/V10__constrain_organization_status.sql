ALTER TABLE organizations
    ADD CONSTRAINT chk_organizations_status
        CHECK (status IN ('ACTIVE', 'SUSPENDED', 'INACTIVE'));
