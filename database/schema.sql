CREATE DATABASE IF NOT EXISTS bluemoon_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE bluemoon_db;

CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    email VARCHAR(120) UNIQUE,
    phone VARCHAR(20),
    -- PENDING cho đến khi một tài khoản đã duyệt chấp nhận; APPROVED dùng được mọi chức năng.
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    reviewed_by BIGINT NULL,
    reviewed_at TIMESTAMP NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_user_reviewer FOREIGN KEY (reviewed_by) REFERENCES users(id)
);

CREATE TABLE IF NOT EXISTS apartments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_code VARCHAR(20) NOT NULL UNIQUE,
    floor_number INT NOT NULL,
    area_m2 DECIMAL(8,2) NOT NULL,
    apartment_type VARCHAR(30) NOT NULL DEFAULT 'RESIDENTIAL',
    owner_name VARCHAR(100)
);

CREATE TABLE IF NOT EXISTS households (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    apartment_id BIGINT NOT NULL,
    head_of_household VARCHAR(100) NOT NULL,
    phone VARCHAR(20),
    move_in_date DATE,
    CONSTRAINT fk_household_apartment FOREIGN KEY (apartment_id) REFERENCES apartments(id)
);

CREATE TABLE IF NOT EXISTS residents (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    household_id BIGINT NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    id_number VARCHAR(20),
    date_of_birth DATE,
    residency_status VARCHAR(30) NOT NULL DEFAULT 'THUONG_TRU',
    note VARCHAR(255),
    CONSTRAINT fk_resident_household FOREIGN KEY (household_id) REFERENCES households(id)
);

CREATE TABLE IF NOT EXISTS fee_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    category VARCHAR(30) NOT NULL,
    billing_type VARCHAR(30) NOT NULL,
    unit_price DECIMAL(12,2) NOT NULL DEFAULT 0,
    billing_cycle VARCHAR(30),
    description VARCHAR(255),
    due_date DATE NULL,
    created_by BIGINT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_fee_creator FOREIGN KEY (created_by) REFERENCES users(id)
);

CREATE TABLE IF NOT EXISTS fee_collections (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    fee_item_id BIGINT NOT NULL,
    household_id BIGINT NOT NULL,
    amount_due DECIMAL(12,2) NOT NULL,
    amount_paid DECIMAL(12,2) NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT 'UNPAID',
    paid_at TIMESTAMP NULL,
    collected_by BIGINT,
    CONSTRAINT fk_collection_fee FOREIGN KEY (fee_item_id) REFERENCES fee_items(id),
    CONSTRAINT fk_collection_household FOREIGN KEY (household_id) REFERENCES households(id),
    CONSTRAINT fk_collection_collector FOREIGN KEY (collected_by) REFERENCES users(id),
    CONSTRAINT uq_collection_fee_household UNIQUE (fee_item_id, household_id)
);

-- Mỗi lần nộp một dòng để giữ đủ lịch sử (fee_collections chỉ lưu tổng đã nộp).
CREATE TABLE IF NOT EXISTS fee_payments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    collection_id BIGINT NOT NULL,
    amount DECIMAL(12,2) NOT NULL,
    paid_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    collected_by BIGINT,
    note VARCHAR(255),
    CONSTRAINT fk_payment_collection FOREIGN KEY (collection_id) REFERENCES fee_collections(id) ON DELETE CASCADE,
    CONSTRAINT fk_payment_collector FOREIGN KEY (collected_by) REFERENCES users(id)
);

-- Lịch sử biến động nhân khẩu (tạm trú, tạm vắng, chuyển đi...). Mỗi biến động một dòng.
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

-- v2.0: xe do các hộ đăng ký. Phí gửi xe của hộ = tổng giá gửi tháng của các xe.
CREATE TABLE IF NOT EXISTS vehicles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    household_id BIGINT NOT NULL,
    vehicle_type VARCHAR(20) NOT NULL,
    license_plate VARCHAR(20) NOT NULL UNIQUE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_vehicle_household FOREIGN KEY (household_id) REFERENCES households(id)
);

-- v2.0: điện / nước tính theo chỉ số công tơ với giá bậc thang.
CREATE TABLE IF NOT EXISTS utility_settings (
    utility_type VARCHAR(30) PRIMARY KEY,
    unit VARCHAR(10) NOT NULL,
    vat_percent DECIMAL(5,2) NOT NULL DEFAULT 0,
    env_fee_percent DECIMAL(5,2) NOT NULL DEFAULT 0,
    note VARCHAR(255) NULL
);

CREATE TABLE IF NOT EXISTS utility_tariffs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    utility_type VARCHAR(30) NOT NULL,
    tier_no INT NOT NULL,
    from_qty DECIMAL(12,2) NOT NULL,
    to_qty DECIMAL(12,2) NULL,
    unit_price DECIMAL(12,2) NOT NULL,
    UNIQUE KEY uq_tariff_tier (utility_type, tier_no)
);

CREATE TABLE IF NOT EXISTS meter_readings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    household_id BIGINT NOT NULL,
    utility_type VARCHAR(30) NOT NULL,
    billing_cycle VARCHAR(7) NOT NULL,
    previous_index DECIMAL(12,2) NOT NULL,
    current_index DECIMAL(12,2) NOT NULL,
    consumption DECIMAL(12,2) NOT NULL,
    amount DECIMAL(15,2) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_meter_household FOREIGN KEY (household_id) REFERENCES households(id),
    UNIQUE KEY uq_meter (household_id, utility_type, billing_cycle)
);
