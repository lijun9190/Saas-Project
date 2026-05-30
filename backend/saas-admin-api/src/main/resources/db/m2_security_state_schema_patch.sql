SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS auth_jwt_invalidated_token (
  token_hash CHAR(64) PRIMARY KEY COMMENT 'JWT 不可逆摘要',
  expires_at DATETIME NOT NULL COMMENT 'Token 自然过期时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '登记时间',
  INDEX idx_jwt_invalidated_expires (expires_at)
) COMMENT='JWT 失效令牌表';

CREATE TABLE IF NOT EXISTS auth_password_reset_token (
  token_hash CHAR(64) PRIMARY KEY COMMENT '重置令牌不可逆摘要',
  email VARCHAR(128) NOT NULL COMMENT '绑定邮箱',
  user_id BIGINT NOT NULL COMMENT '用户ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  expires_at DATETIME NOT NULL COMMENT '令牌过期时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_password_reset_email (email),
  INDEX idx_password_reset_expires (expires_at)
) COMMENT='密码重置令牌表';
