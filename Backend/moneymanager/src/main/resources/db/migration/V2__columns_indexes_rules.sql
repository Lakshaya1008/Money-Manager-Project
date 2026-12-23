ALTER TABLE profile ADD COLUMN IF NOT EXISTS reset_password_token VARCHAR(255);
ALTER TABLE profile ADD COLUMN IF NOT EXISTS reset_password_token_expiry TIMESTAMP(6);
ALTER TABLE profile ADD COLUMN IF NOT EXISTS token_version INTEGER NOT NULL DEFAULT 0;
ALTER TABLE profile ADD COLUMN IF NOT EXISTS activation_token_expiry TIMESTAMP(6);
ALTER TABLE profile ADD COLUMN IF NOT EXISTS emails_enabled BOOLEAN NOT NULL DEFAULT TRUE;

-- Activation links that are still waiting get one more day instead of living forever.
UPDATE profile SET activation_token_expiry = LOCALTIMESTAMP + INTERVAL '1 day'
WHERE activation_token IS NOT NULL AND activation_token_expiry IS NULL;

-- Reset tokens are now stored hashed, so unused plain ones cannot work any more.
UPDATE profile SET reset_password_token = NULL, reset_password_token_expiry = NULL
WHERE reset_password_token IS NOT NULL;

-- Databases created before February 2026 kept only the day; Hibernate never changes a column's type.
DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['tbl_incomes', 'tbl_expenses'] LOOP
        IF EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = current_schema() AND table_name = t
                     AND column_name = 'date' AND data_type = 'date') THEN
            EXECUTE format('ALTER TABLE %I ALTER COLUMN date TYPE TIMESTAMP(6) USING date::timestamp', t);
        END IF;
    END LOOP;
END $$;

-- Old categories were saved as typed ("income"). Anything unreadable is decided by how it is used.
UPDATE tbl_categories SET type = upper(btrim(type)) WHERE type IS DISTINCT FROM upper(btrim(type));
UPDATE tbl_categories c SET type = CASE
        WHEN EXISTS (SELECT 1 FROM tbl_incomes i WHERE i.category_id = c.id) THEN 'INCOME'
        ELSE 'EXPENSE' END
WHERE c.type IS NULL OR c.type NOT IN ('INCOME', 'EXPENSE');

CREATE INDEX IF NOT EXISTS idx_incomes_profile_date ON tbl_incomes (profile_id, date);
CREATE INDEX IF NOT EXISTS idx_expenses_profile_date ON tbl_expenses (profile_id, date);
CREATE INDEX IF NOT EXISTS idx_incomes_category ON tbl_incomes (category_id);
CREATE INDEX IF NOT EXISTS idx_expenses_category ON tbl_expenses (category_id);
CREATE INDEX IF NOT EXISTS idx_categories_profile_type ON tbl_categories (profile_id, type);
CREATE INDEX IF NOT EXISTS idx_profile_activation_token ON profile (activation_token);
CREATE INDEX IF NOT EXISTS idx_profile_reset_token ON profile (reset_password_token);

-- NOT VALID: checks every new or changed row without failing on old ones.
ALTER TABLE tbl_incomes ADD CONSTRAINT chk_income_amount CHECK (amount > 0) NOT VALID;
ALTER TABLE tbl_expenses ADD CONSTRAINT chk_expense_amount CHECK (amount > 0) NOT VALID;
ALTER TABLE tbl_incomes ADD CONSTRAINT chk_income_required CHECK (name IS NOT NULL AND amount IS NOT NULL) NOT VALID;
ALTER TABLE tbl_expenses ADD CONSTRAINT chk_expense_required CHECK (name IS NOT NULL AND amount IS NOT NULL) NOT VALID;
ALTER TABLE tbl_categories ADD CONSTRAINT chk_category_required CHECK (name IS NOT NULL AND type IS NOT NULL) NOT VALID;
ALTER TABLE tbl_categories ADD CONSTRAINT chk_category_type CHECK (type IN ('INCOME', 'EXPENSE')) NOT VALID;

-- One name per user and type. Skipped with a warning if old data already has duplicates.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM tbl_categories GROUP BY profile_id, type, lower(name) HAVING count(*) > 1) THEN
        RAISE WARNING 'uq_category_name not created: duplicate category names exist';
    ELSE
        CREATE UNIQUE INDEX IF NOT EXISTS uq_category_name ON tbl_categories (profile_id, type, lower(name));
    END IF;
END $$;
