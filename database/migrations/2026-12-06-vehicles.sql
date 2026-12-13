-- Dành cho database tạo trước khi có bảng vehicles (phí gửi xe v2.0).
-- Chạy một lần thay vì tạo lại cả database (MySQL 8).
USE bluemoon_db;

CREATE TABLE IF NOT EXISTS vehicles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    household_id BIGINT NOT NULL,
    vehicle_type VARCHAR(20) NOT NULL,
    license_plate VARCHAR(20) NOT NULL UNIQUE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_vehicle_household FOREIGN KEY (household_id) REFERENCES households(id)
);
-- Điện / nước / internet không cần bảng mới: dùng lại fee_items và fee_collections.
