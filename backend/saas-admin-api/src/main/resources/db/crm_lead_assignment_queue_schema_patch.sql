-- 为 CRM 线索补充队列归属和分配复核字段，脚本保持幂等，适用于已有租户数据平滑升级。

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

CALL add_column_if_missing('crm_lead', 'queue_id', '`queue_id` BIGINT NULL COMMENT ''所属线索队列ID'' AFTER `utm_term`');
CALL add_column_if_missing('crm_lead', 'queue_status', '`queue_status` VARCHAR(32) NOT NULL DEFAULT ''unqueued'' COMMENT ''队列状态：unqueued未入队，queued排队中，assigned已分配，review_pending待复核'' AFTER `queue_id`');
CALL add_column_if_missing('crm_lead', 'assignment_review_status', '`assignment_review_status` VARCHAR(32) NOT NULL DEFAULT ''none'' COMMENT ''分配复核状态：none无需复核，pending待复核，approved已通过，rejected已退回'' AFTER `invalid_reason`');
CALL add_column_if_missing('crm_lead', 'assignment_reviewed_by_user_id', '`assignment_reviewed_by_user_id` BIGINT NULL COMMENT ''分配复核人用户ID'' AFTER `assignment_review_status`');
CALL add_column_if_missing('crm_lead', 'assignment_reviewed_at', '`assignment_reviewed_at` DATETIME NULL COMMENT ''分配复核时间'' AFTER `assignment_reviewed_by_user_id`');
CALL add_column_if_missing('crm_lead', 'assignment_review_remark', '`assignment_review_remark` VARCHAR(500) NULL COMMENT ''分配复核备注'' AFTER `assignment_reviewed_at`');
CALL add_index_if_missing('crm_lead', 'idx_tenant_queue_status', 'INDEX `idx_tenant_queue_status` (`tenant_id`, `queue_id`, `queue_status`)');
CALL add_index_if_missing('crm_lead', 'idx_tenant_assignment_review', 'INDEX `idx_tenant_assignment_review` (`tenant_id`, `assignment_review_status`)');

DROP PROCEDURE add_column_if_missing;
DROP PROCEDURE add_index_if_missing;
