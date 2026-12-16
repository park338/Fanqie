ALTER TABLE settings
    ADD COLUMN overtime_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN auto_start_next BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE achievements (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  code VARCHAR(64) NOT NULL,
  unlocked_at DATETIME(6) NOT NULL,
  CONSTRAINT uq_achievements_user_code UNIQUE (user_id, code),
  CONSTRAINT fk_achievements_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  INDEX idx_achievements_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
