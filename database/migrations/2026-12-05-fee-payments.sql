-- For databases created before the fee payments table existed.
-- Run once instead of resetting the database (MySQL 8).
USE bluemoon_db;

ALTER TABLE fee_items ADD COLUMN due_date DATE NULL AFTER description;

ALTER TABLE fee_collections
    ADD CONSTRAINT uq_collection_fee_household UNIQUE (fee_item_id, household_id);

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

-- Turn the old single "last payment" into one history row per collection that was already paid
INSERT INTO fee_payments (collection_id, amount, paid_at, collected_by, note)
SELECT id, amount_paid, COALESCE(paid_at, CURRENT_TIMESTAMP), collected_by, 'Migrated from old data'
FROM fee_collections
WHERE amount_paid > 0
  AND id NOT IN (SELECT collection_id FROM fee_payments);
