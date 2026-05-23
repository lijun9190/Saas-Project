-- M1 销售工作台测试库结构修复脚本
-- 使用范围：仅用于测试库或受控内测库，解决已有库结构落后于当前销售工作台实体字段的问题。
-- 执行边界：本脚本只做缺失表和缺失字段补齐，不清空数据、不删除数据、不写入真实账号或连接信息。

DELIMITER //

CREATE PROCEDURE add_column_if_missing(
  IN target_table VARCHAR(64),
  IN target_column VARCHAR(64),
  IN column_definition TEXT
)
BEGIN
  IF EXISTS (
    SELECT 1
    FROM information_schema.tables
    WHERE table_schema = DATABASE()
      AND table_name = target_table
  ) AND NOT EXISTS (
    SELECT 1
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = target_table
      AND column_name = target_column
  ) THEN
    SET @ddl = CONCAT('ALTER TABLE `', target_table, '` ADD COLUMN ', column_definition);
    PREPARE stmt FROM @ddl;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END IF;
END//

DELIMITER ;

-- 客户优先级是重点客户摘要、客户评分和销售工作台风险判断的基础字段。
CALL add_column_if_missing(
  'crm_customer',
  'priority',
  '`priority` VARCHAR(32) NOT NULL DEFAULT ''normal'' COMMENT ''客户优先级：normal普通，high高，vip重点'' AFTER `contact_name`'
);

-- 商机下次跟进、输单原因和修改时间是工作台商机列表、跟进任务同步和老板看板的实体字段。
CALL add_column_if_missing(
  'crm_opportunity',
  'loss_reason',
  '`loss_reason` VARCHAR(255) NULL COMMENT ''输单原因'' AFTER `status`'
);
CALL add_column_if_missing(
  'crm_opportunity',
  'next_follow_at',
  '`next_follow_at` DATETIME NULL COMMENT ''下次跟进时间'' AFTER `expected_close_date`'
);
CALL add_column_if_missing(
  'crm_opportunity',
  'updated_at',
  '`updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT ''修改时间'' AFTER `created_at`'
);

-- CRM 设置新增提醒阈值和客户评分权重，缺失时销售工作台摘要查询容易因实体字段不匹配失败。
CALL add_column_if_missing(
  'crm_tenant_setting',
  'due_soon_task_hours',
  '`due_soon_task_hours` INT NOT NULL DEFAULT 24 COMMENT ''任务临近截止提醒小时数'' AFTER `monthly_sales_goal_cent`'
);
CALL add_column_if_missing(
  'crm_tenant_setting',
  'opportunity_close_reminder_days',
  '`opportunity_close_reminder_days` INT NOT NULL DEFAULT 7 COMMENT ''预计成交临近提醒天数'' AFTER `due_soon_task_hours`'
);
CALL add_column_if_missing(
  'crm_tenant_setting',
  'customer_priority_score_weight',
  '`customer_priority_score_weight` INT NOT NULL DEFAULT 65 COMMENT ''客户评分优先级权重'' AFTER `opportunity_close_reminder_days`'
);
CALL add_column_if_missing(
  'crm_tenant_setting',
  'customer_unfollowed_score_weight',
  '`customer_unfollowed_score_weight` INT NOT NULL DEFAULT 20 COMMENT ''客户评分未跟进权重'' AFTER `customer_priority_score_weight`'
);
CALL add_column_if_missing(
  'crm_tenant_setting',
  'customer_opportunity_score_weight',
  '`customer_opportunity_score_weight` INT NOT NULL DEFAULT 35 COMMENT ''客户评分商机金额权重'' AFTER `customer_unfollowed_score_weight`'
);

-- 成员目标拆解、商机阶段时间线和客户评分历史是销售工作台近期依赖的结构化表。
CREATE TABLE IF NOT EXISTS crm_member_sales_target (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '目标ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  owner_user_id BIGINT NOT NULL COMMENT '目标成员用户ID',
  target_month CHAR(7) NOT NULL COMMENT '目标月份yyyy-MM',
  target_amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '目标成交金额分',
  updated_by BIGINT NULL COMMENT '最后更新人用户ID',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_owner_month (tenant_id, owner_user_id, target_month),
  INDEX idx_tenant_month (tenant_id, target_month)
) COMMENT='成员销售目标表';

CREATE TABLE IF NOT EXISTS crm_opportunity_stage_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  opportunity_id BIGINT NOT NULL COMMENT '商机ID',
  from_stage VARCHAR(32) NULL COMMENT '原阶段',
  to_stage VARCHAR(32) NOT NULL COMMENT '新阶段',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '变更时间',
  INDEX idx_tenant_customer_changed (tenant_id, customer_id, changed_at),
  INDEX idx_tenant_opportunity_changed (tenant_id, opportunity_id, changed_at)
) COMMENT='商机阶段变更历史表';

CREATE TABLE IF NOT EXISTS crm_customer_score_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  old_score INT NOT NULL COMMENT '变更前评分',
  new_score INT NOT NULL COMMENT '变更后评分',
  old_level VARCHAR(32) NOT NULL COMMENT '变更前等级',
  new_level VARCHAR(32) NOT NULL COMMENT '变更后等级',
  change_reason VARCHAR(255) NOT NULL COMMENT '变化原因',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '变更时间',
  INDEX idx_tenant_customer_changed (tenant_id, customer_id, changed_at)
) COMMENT='客户评分变化历史表';

DROP PROCEDURE IF EXISTS add_column_if_missing;
