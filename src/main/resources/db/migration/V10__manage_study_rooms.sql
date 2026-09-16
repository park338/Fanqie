ALTER TABLE study_rooms ADD COLUMN owner_id BIGINT NULL;
ALTER TABLE study_rooms ADD COLUMN disabled BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE study_rooms ADD CONSTRAINT fk_study_rooms_owner
    FOREIGN KEY (owner_id) REFERENCES users (id) ON DELETE SET NULL;
CREATE INDEX idx_study_rooms_owner ON study_rooms (owner_id);
