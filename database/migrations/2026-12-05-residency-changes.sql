-- Dành cho database tạo trước khi có bảng residency_changes.
-- Chạy một lần thay vì tạo lại cả database.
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

-- Sửa loại căn hộ bị viết sai trước đây
UPDATE apartments SET apartment_type = 'PENTHOUSE' WHERE apartment_type = 'PENHOUSE';
