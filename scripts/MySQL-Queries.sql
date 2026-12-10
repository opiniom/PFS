-- PFS app and this viewer can stay connected at the same time.
USE pfs_local;
SET time_zone = '+00:00';
SELECT DATABASE() AS current_database, VERSION() AS mysql_version;
SELECT id, amount, merchant, source, DATE_ADD(received_at, INTERVAL 9 HOUR) AS received_at_kst, DATE_ADD(captured_at, INTERVAL 9 HOUR) AS captured_at_kst, duplicate_suspected, duplicate_of_id, settled, deleted
FROM ledger_entries ORDER BY id DESC LIMIT 100;
-- Imported pre-account payment history; not assigned to any user.
SELECT id, amount, merchant, source, DATE_ADD(received_at, INTERVAL 9 HOUR) AS received_at_kst
FROM legacy_h2_payments ORDER BY id DESC LIMIT 100;
