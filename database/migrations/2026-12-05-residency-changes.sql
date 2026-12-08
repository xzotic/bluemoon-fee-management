-- For databases created before the residency_changes table existed.
-- Run once instead of resetting the whole database.
USE bluemoon_db;

CREATE TABLE IF NOT EXISTS residency_changes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    resident_id BIGINT NOT NULL,
    change_type VARCHAR(30) NOT NULL,
    from_date DATE NOT NULL,
    to_date DATE NULL,
    reason VARCHAR(255),
    recorded_by VARCHAR(50),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_change_resident FOREIGN KEY (resident_id) REFERENCES residents(id) ON DELETE CASCADE
);

-- Fix the old misspelled apartment type
UPDATE apartments SET apartment_type = 'PENTHOUSE' WHERE apartment_type = 'PENHOUSE';
