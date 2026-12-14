USE wealth_hub;
-- 最小业务表，用于验证登录用户之间的资源隔离。后续再扩展平台和余额。
CREATE TABLE IF NOT EXISTS wealth_hub.asset_account (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    account_name VARCHAR(100) NOT NULL,
    currency CHAR(3) NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    CONSTRAINT uk_account_owner_name_currency UNIQUE (user_id, account_name, currency),
    CONSTRAINT fk_account_owner FOREIGN KEY (user_id) REFERENCES sys_user(id),
    CONSTRAINT chk_account_name CHECK (CHAR_LENGTH(TRIM(account_name)) > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
