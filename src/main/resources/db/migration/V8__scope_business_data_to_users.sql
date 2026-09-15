ALTER TABLE settings ADD COLUMN user_id BIGINT NULL;
ALTER TABLE timer_states ADD COLUMN user_id BIGINT NULL;
ALTER TABLE timer_sessions ADD COLUMN user_id BIGINT NULL;
ALTER TABLE schedule_items ADD COLUMN user_id BIGINT NULL;
ALTER TABLE interruptions ADD COLUMN user_id BIGINT NULL;
ALTER TABLE agent_conversations ADD COLUMN user_id BIGINT NULL;
ALTER TABLE agent_plan_drafts ADD COLUMN user_id BIGINT NULL;

UPDATE settings SET user_id = 1 WHERE user_id IS NULL;
UPDATE timer_states SET user_id = 1 WHERE user_id IS NULL;
UPDATE timer_sessions SET user_id = 1 WHERE user_id IS NULL;
UPDATE schedule_items SET user_id = 1 WHERE user_id IS NULL;
UPDATE interruptions SET user_id = 1 WHERE user_id IS NULL;
UPDATE agent_conversations SET user_id = 1 WHERE user_id IS NULL;
UPDATE agent_plan_drafts SET user_id = 1 WHERE user_id IS NULL;

ALTER TABLE settings MODIFY COLUMN user_id BIGINT NOT NULL;
ALTER TABLE timer_states MODIFY COLUMN user_id BIGINT NOT NULL;
ALTER TABLE timer_sessions MODIFY COLUMN user_id BIGINT NOT NULL;
ALTER TABLE schedule_items MODIFY COLUMN user_id BIGINT NOT NULL;
ALTER TABLE interruptions MODIFY COLUMN user_id BIGINT NOT NULL;
ALTER TABLE agent_conversations MODIFY COLUMN user_id BIGINT NOT NULL;
ALTER TABLE agent_plan_drafts MODIFY COLUMN user_id BIGINT NOT NULL;

ALTER TABLE settings ADD CONSTRAINT uq_settings_user UNIQUE (user_id);
ALTER TABLE timer_states ADD CONSTRAINT uq_timer_states_user UNIQUE (user_id);
ALTER TABLE settings ADD CONSTRAINT fk_settings_user FOREIGN KEY (user_id) REFERENCES users (id);
ALTER TABLE timer_states ADD CONSTRAINT fk_timer_states_user FOREIGN KEY (user_id) REFERENCES users (id);
ALTER TABLE timer_sessions ADD CONSTRAINT fk_timer_sessions_user FOREIGN KEY (user_id) REFERENCES users (id);
ALTER TABLE schedule_items ADD CONSTRAINT fk_schedule_items_user FOREIGN KEY (user_id) REFERENCES users (id);
ALTER TABLE interruptions ADD CONSTRAINT fk_interruptions_user FOREIGN KEY (user_id) REFERENCES users (id);
ALTER TABLE agent_conversations ADD CONSTRAINT fk_agent_conversations_user FOREIGN KEY (user_id) REFERENCES users (id);
ALTER TABLE agent_plan_drafts ADD CONSTRAINT fk_agent_plan_drafts_user FOREIGN KEY (user_id) REFERENCES users (id);

CREATE INDEX idx_timer_sessions_user_started ON timer_sessions (user_id, started_at);
CREATE INDEX idx_schedule_items_user_start ON schedule_items (user_id, start_at);
CREATE INDEX idx_interruptions_user_occurred ON interruptions (user_id, occurred_at);
CREATE INDEX idx_agent_plan_drafts_user_created ON agent_plan_drafts (user_id, created_at);
