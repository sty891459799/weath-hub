CREATE TABLE IF NOT EXISTS wealth_hub.portfolio_daily_snapshot (
    user_id BIGINT NOT NULL,
    snapshot_date DATE NOT NULL,
    market_value DECIMAL(38,12) NULL,
    realized_pnl DECIMAL(38,12) NULL,
    unrealized_pnl DECIMAL(38,12) NULL,
    ledger_version CHAR(64) NOT NULL,
    calculated_at_utc DATETIME(3) NOT NULL,
    PRIMARY KEY (user_id, snapshot_date),
    CONSTRAINT fk_portfolio_daily_user FOREIGN KEY (user_id) REFERENCES wealth_hub.sys_user(id)
) ENGINE=InnoDB;
