ALTER TABLE wealth_hub.closing_quote_publication
    MODIFY COLUMN quote_date DATE NULL,
    ADD COLUMN refresh_run_count BIGINT UNSIGNED NOT NULL DEFAULT 0,
    ADD COLUMN last_refresh_started_at_utc DATETIME(3) NULL;

-- Support installations that never created the legacy stats table.
CREATE TABLE IF NOT EXISTS wealth_hub.closing_quote_refresh_stats (
    id TINYINT NOT NULL PRIMARY KEY,
    run_count BIGINT UNSIGNED NOT NULL,
    last_started_at_utc DATETIME(3) NOT NULL
) ENGINE=InnoDB;

INSERT INTO wealth_hub.closing_quote_publication
    (id, refresh_run_count, last_refresh_started_at_utc)
SELECT legacy.id, legacy.run_count, legacy.last_started_at_utc
FROM wealth_hub.closing_quote_refresh_stats AS legacy
WHERE legacy.id = 1
ON DUPLICATE KEY UPDATE
    refresh_run_count = legacy.run_count,
    last_refresh_started_at_utc = legacy.last_started_at_utc;

DROP TABLE wealth_hub.closing_quote_refresh_stats;
