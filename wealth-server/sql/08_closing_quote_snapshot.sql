CREATE TABLE IF NOT EXISTS wealth_hub.closing_quote (
    quote_date DATE NOT NULL,
    symbol VARCHAR(16) NOT NULL,
    close_price DECIMAL(24,10) NOT NULL,
    price_change DECIMAL(24,12) NULL,
    PRIMARY KEY (quote_date, symbol)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS wealth_hub.closing_quote_publication (
    id TINYINT NOT NULL PRIMARY KEY,
    quote_date DATE NOT NULL
) ENGINE=InnoDB;
