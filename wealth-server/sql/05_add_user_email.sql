-- 仅对旧版 sys_user 执行一次。旧账号可保留 NULL，新注册必须提供邮箱。
ALTER TABLE wealth_hub.sys_user
    ADD COLUMN email VARCHAR(254) NULL AFTER username,
    ADD CONSTRAINT uk_sys_user_email UNIQUE (email);
