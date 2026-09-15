ALTER TABLE tasks ADD COLUMN user_id BIGINT NULL;
CREATE INDEX idx_tasks_user_sort ON tasks (user_id, sort_order, id);
ALTER TABLE tasks ADD CONSTRAINT fk_tasks_user FOREIGN KEY (user_id) REFERENCES users (id);
