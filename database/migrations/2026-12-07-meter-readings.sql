-- For databases created before meter-reading billing existed. Safe to run more than once (MySQL 8).
USE bluemoon_db;

-- v2.0: electricity / water billed from meter readings with progressive (bac thang) prices.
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

-- Price lists. A tier covers the quantities in (from_qty, to_qty]; NULL means "and above".
-- Electricity: Quyet dinh 2892/QD-BCT, 5 bac, hieu luc tu 01/11/2026, chua gom VAT. VAT 8% den het 31/12/2026.
-- Water: SAMPLE prices only. Replace them with the tariff of your water supplier.
INSERT IGNORE INTO utility_settings (utility_type, unit, vat_percent, env_fee_percent, note) VALUES
('ELECTRICITY', 'kWh', 8.00, 0.00, 'Quyet dinh 2892/QD-BCT, hieu luc tu 01/11/2026. VAT 8% den het 31/12/2026, can cap nhat khi thue doi.'),
('WATER', 'm3', 5.00, 10.00, 'Bieu gia MAU. Hay cap nhat theo thong bao cua don vi cap nuoc. VAT 5%, phi bao ve moi truong 10%.');

INSERT IGNORE INTO utility_tariffs (utility_type, tier_no, from_qty, to_qty, unit_price) VALUES
('ELECTRICITY', 1, 0, 100, 1901),
('ELECTRICITY', 2, 100, 200, 2289),
('ELECTRICITY', 3, 200, 400, 2894),
('ELECTRICITY', 4, 400, 700, 3456),
('ELECTRICITY', 5, 700, NULL, 3844),
('WATER', 1, 0, 10, 8500),
('WATER', 2, 10, 20, 9900),
('WATER', 3, 20, 30, 16000),
('WATER', 4, 30, NULL, 27000);
