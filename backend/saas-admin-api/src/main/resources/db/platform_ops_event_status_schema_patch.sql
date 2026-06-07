-- 平台异常事件处理状态字段补丁
ALTER TABLE platform_ops_event
  ADD COLUMN handled_by_user_id BIGINT NULL COMMENT '处理人用户ID',
  ADD COLUMN handled_at DATETIME NULL COMMENT '处理时间',
  ADD COLUMN handling_remark VARCHAR(500) NULL COMMENT '脱敏处理备注';
