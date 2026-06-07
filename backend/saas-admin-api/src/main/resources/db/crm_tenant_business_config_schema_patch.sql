CREATE TABLE IF NOT EXISTS crm_tenant_business_config (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '配置ID',
  tenant_id BIGINT NULL COMMENT '租户ID，NULL表示平台默认配置',
  config_category VARCHAR(64) NOT NULL COMMENT '配置分类',
  config_key VARCHAR(128) NOT NULL COMMENT '配置键',
  config_value TEXT NOT NULL COMMENT '配置值',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  version INT NOT NULL DEFAULT 1 COMMENT '配置版本',
  config_source VARCHAR(32) NOT NULL DEFAULT 'tenant' COMMENT '配置来源：platform平台默认，tenant租户覆盖',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_config_key (tenant_id, config_category, config_key),
  INDEX idx_config_category_key (config_category, config_key)
) COMMENT='租户业务配置中心表';

CREATE TABLE IF NOT EXISTS crm_tenant_dictionary_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '字典项ID',
  tenant_id BIGINT NULL COMMENT '租户ID，NULL表示平台默认字典',
  dictionary_type VARCHAR(64) NOT NULL COMMENT '字典类型',
  item_code VARCHAR(64) NOT NULL COMMENT '字典项编码',
  item_name VARCHAR(128) NOT NULL COMMENT '字典项名称',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '排序值',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  built_in TINYINT NOT NULL DEFAULT 0 COMMENT '是否系统内置',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_dictionary_item (tenant_id, dictionary_type, item_code),
  INDEX idx_dictionary_type_sort (dictionary_type, sort_order)
) COMMENT='租户业务字典项表';

CREATE TABLE IF NOT EXISTS crm_tenant_stage_config (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '阶段配置ID',
  tenant_id BIGINT NULL COMMENT '租户ID，NULL表示平台默认阶段',
  stage_group VARCHAR(64) NOT NULL COMMENT '阶段分组',
  stage_code VARCHAR(64) NOT NULL COMMENT '阶段编码',
  stage_name VARCHAR(128) NOT NULL COMMENT '阶段名称',
  stage_type VARCHAR(32) NOT NULL DEFAULT 'open' COMMENT '阶段类型：open推进中，won赢单，lost输单，closed关闭',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '排序值',
  default_stage TINYINT NOT NULL DEFAULT 0 COMMENT '是否默认阶段',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  built_in TINYINT NOT NULL DEFAULT 0 COMMENT '是否系统内置',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_stage_config (tenant_id, stage_group, stage_code),
  INDEX idx_stage_group_sort (stage_group, sort_order)
) COMMENT='租户阶段配置表';

CREATE TABLE IF NOT EXISTS crm_tenant_field_config (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '字段配置ID',
  tenant_id BIGINT NULL COMMENT '租户ID，NULL表示平台默认字段',
  user_id BIGINT NULL COMMENT '用户ID，NULL表示租户级配置',
  object_type VARCHAR(32) NOT NULL COMMENT 'CRM对象类型',
  field_code VARCHAR(128) NOT NULL COMMENT '字段编码',
  display_name VARCHAR(128) NOT NULL COMMENT '字段显示名称',
  visible TINYINT NOT NULL DEFAULT 1 COMMENT '是否显示',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '排序值',
  default_hidden TINYINT NOT NULL DEFAULT 0 COMMENT '是否默认隐藏',
  sensitive_field TINYINT NOT NULL DEFAULT 0 COMMENT '是否敏感字段',
  scope VARCHAR(32) NOT NULL DEFAULT 'tenant' COMMENT '配置范围：tenant租户，user用户',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_user_object_field (tenant_id, user_id, object_type, field_code, scope),
  INDEX idx_tenant_object_field_sort (tenant_id, object_type, scope, sort_order)
) COMMENT='租户字段显示配置表';
