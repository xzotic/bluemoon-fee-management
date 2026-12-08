USE bluemoon_db;

-- Password for sample users below is: Admin@123
INSERT INTO users (username, password_hash, full_name, email, phone, role) VALUES
('admin', '$2a$10$cDLUNeIR.yH6roITV6zKkumL9kMkQFFA2/wSP3otZwF8rmfSNr4R6', 'Nguyen Van An', 'bqt.bluemoon@example.com', '0912345678', 'BQT_ADMIN'),
('thukyc1', '$2a$10$cDLUNeIR.yH6roITV6zKkumL9kMkQFFA2/wSP3otZwF8rmfSNr4R6', 'Tran Thi Binh', 'binh.bqt@example.com', '0987654321', 'BQT_MEMBER');

INSERT INTO apartments (room_code, floor_number, area_m2, apartment_type, owner_name) VALUES
('P0501', 5, 75.00, 'RESIDENTIAL', 'Le Minh Cuong'),
('P0502', 5, 85.50, 'RESIDENTIAL', 'Pham Thu Dung'),
('K0101', 1, 45.00, 'KIOT', 'Hoang Van Em');

INSERT INTO households (apartment_id, head_of_household, phone, move_in_date) VALUES
(1, 'Le Minh Cuong', '0901112233', '2023-08-15'),
(2, 'Pham Thu Dung', '0904445566', '2023-09-01');

INSERT INTO residents (household_id, full_name, id_number, date_of_birth, residency_status, note) VALUES
(1, 'Le Minh Cuong', '001090000001', '1990-05-12', 'THUONG_TRU', 'Chu ho'),
(1, 'Nguyen Thi Hoa', '001192000002', '1992-11-20', 'TAM_TRU', 'Vo chu ho'),
(2, 'Pham Thu Dung', '001188000003', '1988-03-04', 'THUONG_TRU', 'Chu ho');

INSERT INTO fee_items (name, category, billing_type, unit_price, billing_cycle, description, created_by) VALUES
('Phi dich vu chung cu thang 11/2026', 'SERVICE', 'MANDATORY_AREA', 10000.00, '2026-11', 'Phi dich vu tinh theo dien tich m2', 1),
('Phi quan ly chung cu thang 11/2026', 'MANAGEMENT', 'MANDATORY_AREA', 7000.00, '2026-11', 'Phi quan ly 7.000d/m2', 1),
('Quy vi nguoi ngheo dot 2/2026', 'CONTRIBUTION', 'VOLUNTARY', 0.00, '2026-Q4', 'Khoan dong gop tu nguyen', 1);

INSERT INTO fee_collections (fee_item_id, household_id, amount_due, amount_paid, status, paid_at, collected_by) VALUES
(1, 1, 750000.00, 750000.00, 'PAID', '2026-11-10 09:30:00', 1),
(1, 2, 855000.00, 0.00, 'UNPAID', NULL, NULL),
(3, 1, 200000.00, 200000.00, 'PAID', '2026-11-12 14:15:00', 2);

INSERT INTO residency_changes (resident_id, change_type, from_date, to_date, reason, recorded_by) VALUES
(2, 'TAM_TRU', '2023-08-15', NULL, 'Dang ky tam tru dai han', 'admin');

UPDATE fee_items SET due_date = '2026-11-30' WHERE id IN (1, 2);

INSERT INTO fee_payments (collection_id, amount, paid_at, collected_by, note) VALUES
(1, 750000.00, '2026-11-10 09:30:00', 1, 'Nop tien mat'),
(3, 200000.00, '2026-11-12 14:15:00', 2, 'Dong gop quy');

-- v2.0 sample data: vehicles, one parking fee and one electricity fee for 2026-11.
-- (Assumes a fresh database: fee_items ids 4-5 and fee_collections ids 4-6 follow the rows above.)
INSERT INTO vehicles (household_id, vehicle_type, license_plate) VALUES
(1, 'MOTORBIKE', '29A1-123.45'),
(1, 'MOTORBIKE', '29B2-678.90'),
(1, 'CAR', '30K-111.22'),
(2, 'MOTORBIKE', '30E1-555.66');

INSERT INTO fee_items (name, category, billing_type, unit_price, billing_cycle, description, due_date, created_by) VALUES
('Phi gui xe thang 11/2026', 'PARKING', 'PER_VEHICLE', 0.00, '2026-11', 'Xe may 70.000d/xe, o to 1.200.000d/xe moi thang', '2026-11-30', 1),
('Tien dien thang 11/2026', 'ELECTRICITY', 'MANUAL', 0.00, '2026-11', 'BQT thu ho theo thong bao cua nha cung cap', '2026-11-30', 1);

INSERT INTO fee_collections (fee_item_id, household_id, amount_due, amount_paid, status, paid_at, collected_by) VALUES
(4, 1, 1340000.00, 0.00, 'UNPAID', NULL, NULL),
(4, 2, 70000.00, 0.00, 'UNPAID', NULL, NULL),
(5, 1, 520000.00, 520000.00, 'PAID', '2026-11-15 10:00:00', 2);

INSERT INTO fee_payments (collection_id, amount, paid_at, collected_by, note) VALUES
(6, 520000.00, '2026-11-15 10:00:00', 2, 'Nop tien dien');

-- Price lists. A tier covers the quantities in (from_qty, to_qty]; NULL means "and above".
-- Electricity: Quyet dinh 2892/QD-BCT, 5 bac, hieu luc tu 01/11/2026, chua gom VAT. VAT 8% den het 31/12/2026.
-- Water: SAMPLE prices only. Replace them with the tariff of your water supplier.
INSERT INTO utility_settings (utility_type, unit, vat_percent, env_fee_percent, note) VALUES
('ELECTRICITY', 'kWh', 8.00, 0.00, 'Quyet dinh 2892/QD-BCT, hieu luc tu 01/11/2026. VAT 8% den het 31/12/2026, can cap nhat khi thue doi.'),
('WATER', 'm3', 5.00, 10.00, 'Bieu gia MAU. Hay cap nhat theo thong bao cua don vi cap nuoc. VAT 5%, phi bao ve moi truong 10%.');

INSERT INTO utility_tariffs (utility_type, tier_no, from_qty, to_qty, unit_price) VALUES
('ELECTRICITY', 1, 0, 100, 1901),
('ELECTRICITY', 2, 100, 200, 2289),
('ELECTRICITY', 3, 200, 400, 2894),
('ELECTRICITY', 4, 400, 700, 3456),
('ELECTRICITY', 5, 700, NULL, 3844),
('WATER', 1, 0, 10, 8500),
('WATER', 2, 10, 20, 9900),
('WATER', 3, 20, 30, 16000),
('WATER', 4, 30, NULL, 27000);
