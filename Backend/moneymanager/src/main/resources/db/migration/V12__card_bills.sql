-- the day a card's statement is made and the day it is due; the bill itself is worked out from the entries
ALTER TABLE accounts ADD COLUMN statement_day INTEGER CHECK (statement_day BETWEEN 1 AND 31);
ALTER TABLE accounts ADD COLUMN due_day INTEGER CHECK (due_day BETWEEN 1 AND 31);
-- typed in from the statement; ignored once a newer statement is made
ALTER TABLE accounts ADD COLUMN minimum_due NUMERIC(38, 2) CHECK (minimum_due > 0);
ALTER TABLE accounts ADD COLUMN minimum_due_on DATE;
-- the due date last mailed about
ALTER TABLE accounts ADD COLUMN reminded_for DATE;
