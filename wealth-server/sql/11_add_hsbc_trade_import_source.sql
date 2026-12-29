ALTER TABLE wealth_hub.hsbc_trade
    ADD COLUMN import_source ENUM('PDF', 'MANUAL') NOT NULL DEFAULT 'PDF';

UPDATE wealth_hub.hsbc_trade
SET import_source = 'MANUAL'
WHERE source_ref LIKE 'MANUAL:%' AND import_source = 'PDF';
