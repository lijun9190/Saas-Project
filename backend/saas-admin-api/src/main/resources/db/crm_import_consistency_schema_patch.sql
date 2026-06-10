-- 为旧库导入任务和批次增加同租户关系约束；存在孤儿批次时外键 DDL 会失败并要求先人工核对。
DROP PROCEDURE IF EXISTS add_import_index_if_missing;
DROP PROCEDURE IF EXISTS add_import_foreign_key_if_missing;

DELIMITER //

CREATE PROCEDURE add_import_index_if_missing(
  IN target_table VARCHAR(64),
  IN target_index VARCHAR(64),
  IN index_definition TEXT
)
BEGIN
  IF EXISTS (
    SELECT 1 FROM information_schema.tables
    WHERE table_schema = DATABASE() AND table_name = target_table
  ) AND NOT EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = target_table AND index_name = target_index
  ) THEN
    SET @ddl = CONCAT('ALTER TABLE `', target_table, '` ADD ', index_definition);
    PREPARE stmt FROM @ddl;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END IF;
END//

CREATE PROCEDURE add_import_foreign_key_if_missing(
  IN target_table VARCHAR(64),
  IN target_constraint VARCHAR(64),
  IN constraint_definition TEXT
)
BEGIN
  IF EXISTS (
    SELECT 1 FROM information_schema.tables
    WHERE table_schema = DATABASE() AND table_name = target_table
  ) AND NOT EXISTS (
    SELECT 1 FROM information_schema.referential_constraints
    WHERE constraint_schema = DATABASE() AND constraint_name = target_constraint
  ) THEN
    SET @ddl = CONCAT('ALTER TABLE `', target_table, '` ADD ', constraint_definition);
    PREPARE stmt FROM @ddl;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END IF;
END//

DELIMITER ;

CALL add_import_index_if_missing(
  'crm_import_job',
  'uk_import_job_tenant_id',
  'UNIQUE INDEX `uk_import_job_tenant_id` (`tenant_id`, `id`)'
);

CALL add_import_foreign_key_if_missing(
  'crm_import_batch',
  'fk_import_batch_job',
  'CONSTRAINT `fk_import_batch_job` FOREIGN KEY (`tenant_id`, `job_id`) REFERENCES `crm_import_job` (`tenant_id`, `id`)'
);

DROP PROCEDURE IF EXISTS add_import_foreign_key_if_missing;
DROP PROCEDURE IF EXISTS add_import_index_if_missing;
