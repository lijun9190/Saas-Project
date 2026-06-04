ALTER TABLE crm_report_view
  ADD COLUMN field_config TEXT NULL COMMENT '字段偏好JSON' AFTER sort_config;
