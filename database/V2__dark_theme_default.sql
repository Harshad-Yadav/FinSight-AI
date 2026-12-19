-- Make the requested dark fintech theme the initial appearance while keeping
-- the light theme available as a user preference.
ALTER TABLE user_preferences ALTER COLUMN theme SET DEFAULT 'DARK';
UPDATE user_preferences SET theme='DARK', updated_at=now();
