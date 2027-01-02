-- Each person you lend to or borrow from is an account: above 0 they owe you, below 0 you owe them.
ALTER TABLE accounts DROP CONSTRAINT accounts_type_check;
ALTER TABLE accounts ADD CONSTRAINT accounts_type_check
    CHECK (type IN ('CASH', 'BANK', 'WALLET', 'CARD', 'PERSON'));
ALTER TABLE accounts ADD COLUMN due_date DATE; -- people only: when it is to be paid back
