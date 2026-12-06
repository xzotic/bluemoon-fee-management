-- For databases created before the vehicles table existed (v2.0 parking fee).
-- Run once instead of resetting the whole database (MySQL 8).
USE bluemoon_db;

CREATE TABLE IF NOT EXISTS vehicles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    household_id BIGINT NOT NULL,
    vehicle_type VARCHAR(20) NOT NULL,
    license_plate VARCHAR(20) NOT NULL UNIQUE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_vehicle_household FOREIGN KEY (household_id) REFERENCES households(id)
);
-- Electricity / water / internet need no new table: they reuse fee_items and fee_collections.
