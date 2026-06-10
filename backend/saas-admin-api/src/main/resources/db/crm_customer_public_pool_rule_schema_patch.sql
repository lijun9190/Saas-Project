-- 为 CRM 客户补充公海规则结构字段，脚本保持幂等，只追加字段和索引。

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

CALL add_column_if_missing('crm_customer', 'public_pool_status', '`public_pool_status` VARCHAR(32) NOT NULL DEFAULT ''owned'' COMMENT ''公海状态：owned已分配，public_pool公海中，pending_recycle待回收，review_pending待复核'' AFTER `health_status`');
CALL add_column_if_missing('crm_customer', 'public_pool_reason', '`public_pool_reason` VARCHAR(255) NULL COMMENT ''公海回收原因'' AFTER `public_pool_status`');
CALL add_column_if_missing('crm_customer', 'public_pool_retain_until', '`public_pool_retain_until` DATETIME NULL COMMENT ''公海保留截止时间'' AFTER `public_pool_reason`');
CALL add_column_if_missing('crm_customer', 'public_pool_due_at', '`public_pool_due_at` DATETIME NULL COMMENT ''公海到期提醒时间'' AFTER `public_pool_retain_until`');
CALL add_column_if_missing('crm_customer', 'public_pool_review_status', '`public_pool_review_status` VARCHAR(32) NOT NULL DEFAULT ''none'' COMMENT ''公海复核状态：none无需复核，pending待复核，approved已通过，rejected已退回'' AFTER `public_pool_due_at`');
CALL add_column_if_missing('crm_customer', 'public_pool_reviewed_by_user_id', '`public_pool_reviewed_by_user_id` BIGINT NULL COMMENT ''公海复核人用户ID'' AFTER `public_pool_review_status`');
CALL add_column_if_missing('crm_customer', 'public_pool_reviewed_at', '`public_pool_reviewed_at` DATETIME NULL COMMENT ''公海复核时间'' AFTER `public_pool_reviewed_by_user_id`');
CALL add_column_if_missing('crm_customer', 'public_pool_review_remark', '`public_pool_review_remark` VARCHAR(500) NULL COMMENT ''公海复核备注'' AFTER `public_pool_reviewed_at`');
CALL add_index_if_missing('crm_customer', 'idx_tenant_public_pool_status', 'INDEX `idx_tenant_public_pool_status` (`tenant_id`, `public_pool_status`, `public_pool_due_at`)');
CALL add_index_if_missing('crm_customer', 'idx_tenant_public_pool_review', 'INDEX `idx_tenant_public_pool_review` (`tenant_id`, `public_pool_review_status`)');

DROP PROCEDURE add_column_if_missing;
DROP PROCEDURE add_index_if_missing;
