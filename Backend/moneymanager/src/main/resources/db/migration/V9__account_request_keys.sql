-- one account, card or UPI ID for one save, however often it is sent
ALTER TABLE accounts ADD COLUMN request_key UUID;
CREATE UNIQUE INDEX uq_account_request ON accounts (profile_id, request_key);
ALTER TABLE payment_methods ADD COLUMN request_key UUID;
CREATE UNIQUE INDEX uq_method_request ON payment_methods (account_id, request_key);
