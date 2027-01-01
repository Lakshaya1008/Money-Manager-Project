-- The old column keeps its name and now means the 10 PM reminder, so the running server does not break
-- while the new one is released.
ALTER TABLE profile ADD COLUMN reports_enabled BOOLEAN NOT NULL DEFAULT TRUE;
UPDATE profile SET reports_enabled = emails_enabled;
-- true for everyone already signed up, so they are not asked
ALTER TABLE profile ADD COLUMN emails_asked BOOLEAN NOT NULL DEFAULT TRUE;
-- an account not yet activated has never signed in, so it is asked like a new one
UPDATE profile SET emails_enabled = FALSE, reports_enabled = FALSE, emails_asked = FALSE WHERE is_active IS NOT TRUE;
