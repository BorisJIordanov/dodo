-- Empty for people who never sign in, such as a spot holder registered by an operator.
ALTER TABLE user_account ADD COLUMN password_hash text;
-- Emails are saved in lower case, so one address cannot have two accounts.
ALTER TABLE user_account ADD CHECK (email = lower(email));
