INSERT INTO users (id, username, password_hash, nickname, status, created_at, updated_at)
SELECT 1, 'legacy-user', '$2a$10$7EqJtq98hPqEX7fNZaFWoO5oYfT3y4Qe6h2wzH7R2Qxw4f9gK9N3S', '本地用户', 'ACTIVE', CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6)
WHERE NOT EXISTS (SELECT 1 FROM users WHERE id = 1);

UPDATE tasks SET user_id = 1 WHERE user_id IS NULL;
ALTER TABLE tasks MODIFY COLUMN user_id BIGINT NOT NULL;
