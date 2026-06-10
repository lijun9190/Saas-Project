-- 为 CRM 线索补充结构化 Campaign 关联和培育字段，脚本保持幂等，适用于已有租户数据平滑升级。

DELIMITER //

CREATE PROCEDURE add_column_if_missing(
    IN table_name_value VARCHAR(64),
    IN column_name_value VARCHAR(64),
    IN ddl_value TEXT
)
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = table_name_value
          AND COLUMN_NAME = column_name_value
    ) THEN
        SET @ddl = CONCAT('ALTER TABLE `', table_name_value, '` ADD COLUMN ', ddl_value);
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END//

CREATE PROCEDURE add_index_if_missing(
    IN table_name_value VARCHAR(64),
    IN index_name_value VARCHAR(64),
    IN ddl_value TEXT
)
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = table_name_value
          AND INDEX_NAME = index_name_value
    ) THEN
        SET @ddl = CONCAT('ALTER TABLE `', table_name_value, '` ADD ', ddl_value);
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END//

DELIMITER ;

CALL add_column_if_missing('crm_lead', 'campaign_id', '`campaign_id` BIGINT NULL COMMENT ''关联Campaign ID'' AFTER `campaign`');
CALL add_column_if_missing('crm_lead', 'nurture_stage', '`nurture_stage` VARCHAR(32) NOT NULL DEFAULT ''new'' COMMENT ''培育阶段：new新线索，nurturing培育中，qualified已合格，invalid无效'' AFTER `status`');
CALL add_column_if_missing('crm_lead', 'lead_score', '`lead_score` INT NOT NULL DEFAULT 0 COMMENT ''线索评分'' AFTER `nurture_stage`');
CALL add_column_if_missing('crm_lead', 'sla_deadline_at', '`sla_deadline_at` DATETIME NULL COMMENT ''首次响应SLA截止时间'' AFTER `lead_score`');
CALL add_column_if_missing('crm_lead', 'first_response_at', '`first_response_at` DATETIME NULL COMMENT ''首次响应时间'' AFTER `sla_deadline_at`');
CALL add_column_if_missing('crm_lead', 'invalid_reason', '`invalid_reason` VARCHAR(255) NULL COMMENT ''无效原因'' AFTER `first_response_at`');
CALL add_index_if_missing('crm_lead', 'idx_tenant_campaign', 'INDEX `idx_tenant_campaign` (`tenant_id`, `campaign_id`)');
CALL add_index_if_missing('crm_lead', 'idx_tenant_nurture_stage', 'INDEX `idx_tenant_nurture_stage` (`tenant_id`, `nurture_stage`, `sla_deadline_at`)');

DROP PROCEDURE add_column_if_missing;
DROP PROCEDURE add_index_if_missing;
