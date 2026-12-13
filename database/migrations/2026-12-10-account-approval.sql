-- Thay phân quyền theo vai trò bằng duyệt tài khoản: mọi tài khoản APPROVED dùng được mọi chức năng,
-- tài khoản mới ở trạng thái PENDING cho đến khi được một tài khoản đã duyệt chấp nhận.
-- Chạy một lần trên database tạo trước thay đổi này (MySQL 8).
USE bluemoon_db;

ALTER TABLE users
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'PENDING' AFTER phone,
    ADD COLUMN reviewed_by BIGINT NULL AFTER status,
    ADD COLUMN reviewed_at TIMESTAMP NULL AFTER reviewed_by,
    ADD CONSTRAINT fk_user_reviewer FOREIGN KEY (reviewed_by) REFERENCES users(id);

-- Quản trị viên cũ giữ nguyên quyền. Tài khoản tự đăng ký theo cách cũ sẽ ở trạng thái PENDING
-- để được duyệt lại ở màn hình Duyệt tài khoản.
UPDATE users SET status = 'APPROVED' WHERE role = 'BQT_ADMIN';

ALTER TABLE users DROP COLUMN role;
