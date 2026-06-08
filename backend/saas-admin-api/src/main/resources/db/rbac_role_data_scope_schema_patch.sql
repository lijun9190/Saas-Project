DROP PROCEDURE IF EXISTS add_column_if_missing;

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

CALL add_column_if_missing(
  'sys_role',
  'data_scope',
  '`data_scope` VARCHAR(32) NOT NULL DEFAULT ''self'' COMMENT ''数据范围：self本人，department本部门，department_and_children部门及下级，all全租户'' AFTER `built_in`'
);

UPDATE sys_role
SET data_scope = 'all'
WHERE role_scope = 'tenant'
  AND role_code IN ('owner', 'admin', 'tenant_admin');

UPDATE sys_role
SET data_scope = 'department_and_children'
WHERE role_scope = 'tenant'
  AND role_code = 'department_manager';

DROP PROCEDURE IF EXISTS add_column_if_missing;
