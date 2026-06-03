-- 为旧库用户账号补齐会话版本字段，旧账号默认版本为 0，避免现有 JWT 校验规则上线前破坏登录兼容性。
ALTER TABLE sys_user
  ADD COLUMN session_version BIGINT NOT NULL DEFAULT 0 COMMENT '会话版本号',
  ADD COLUMN credentials_updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '凭证更新时间',
  ADD INDEX idx_user_session_version (id, session_version);
