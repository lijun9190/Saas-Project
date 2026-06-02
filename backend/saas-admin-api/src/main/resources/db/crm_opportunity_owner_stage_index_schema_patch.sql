-- 使用范围：仅用于测试库、内测库或受控升级库，修正旧库商机负责人阶段索引缺少销售管道字段的问题。
-- 执行边界：本脚本只重建 crm_opportunity 的查询索引，不删除业务数据、不清空数据、不写入真实账号或连接信息。

DELIMITER //

CREATE PROCEDURE rebuild_opportunity_owner_stage_index_if_outdated()
BEGIN
  IF EXISTS (
    SELECT 1
    FROM information_schema.tables
    WHERE table_schema = DATABASE()
      AND table_name = 'crm_opportunity'
  ) AND EXISTS (
    SELECT 1
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'crm_opportunity'
      AND column_name = 'pipeline_code'
  ) THEN
    SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index)
    INTO @owner_stage_index_columns
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'crm_opportunity'
      AND index_name = 'idx_tenant_owner_stage';

    IF @owner_stage_index_columns IS NULL THEN
      ALTER TABLE crm_opportunity
        ADD INDEX idx_tenant_owner_stage (tenant_id, owner_user_id, pipeline_code, stage);
    ELSEIF @owner_stage_index_columns <> 'tenant_id,owner_user_id,pipeline_code,stage' THEN
      ALTER TABLE crm_opportunity
        DROP INDEX idx_tenant_owner_stage,
        ADD INDEX idx_tenant_owner_stage (tenant_id, owner_user_id, pipeline_code, stage);
    END IF;
  END IF;
END//

DELIMITER ;

CALL rebuild_opportunity_owner_stage_index_if_outdated();

DROP PROCEDURE rebuild_opportunity_owner_stage_index_if_outdated;
