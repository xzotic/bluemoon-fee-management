-- Replaces roles with account approval: every APPROVED account can use every feature,
-- new accounts stay PENDING until an approved account accepts them.
-- Run once on a database created before this change (MySQL 8).
USE bluemoon_db;

ALTER TABLE users
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'PENDING' AFTER phone,
    ADD COLUMN reviewed_by BIGINT NULL AFTER status,
    ADD COLUMN reviewed_at TIMESTAMP NULL AFTER reviewed_by,
    ADD CONSTRAINT fk_user_reviewer FOREIGN KEY (reviewed_by) REFERENCES users(id);

-- Former administrators keep their access. Accounts that signed themselves up under the old open
-- registration stay PENDING, so an administrator reviews them in the new Accounts screen.
UPDATE users SET status = 'APPROVED' WHERE role = 'BQT_ADMIN';

ALTER TABLE users DROP COLUMN role;
