CREATE TABLE IF NOT EXISTS wealth_hub.hsbc_trade (
    user_id BIGINT NOT NULL,
    source_ref VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    symbol VARCHAR(16) NOT NULL,
    side VARCHAR(4) NOT NULL,
    trade_date DATE NOT NULL,
    settlement_date DATE NOT NULL,
    price DECIMAL(24,10) NOT NULL,
    quantity INT NOT NULL,
    settlement_amount DECIMAL(24,10) NOT NULL,
    currency CHAR(3) NOT NULL DEFAULT 'USD',
    PRIMARY KEY (user_id, source_ref),
    CONSTRAINT fk_hsbc_trade_user FOREIGN KEY (user_id) REFERENCES wealth_hub.sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
