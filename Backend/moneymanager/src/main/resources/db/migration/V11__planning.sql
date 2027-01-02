-- a monthly limit on a spending category, and what safe to spend needs from the profile
ALTER TABLE tbl_categories ADD COLUMN monthly_limit NUMERIC(38, 2) CHECK (monthly_limit > 0);
ALTER TABLE profile ADD COLUMN payday INTEGER CHECK (payday BETWEEN 1 AND 31);
ALTER TABLE profile ADD COLUMN monthly_savings_target NUMERIC(38, 2) CHECK (monthly_savings_target >= 0);
