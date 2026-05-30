ALTER TABLE crm_lead
  ADD COLUMN channel VARCHAR(64) NULL COMMENT '获客渠道' AFTER email,
  ADD COLUMN campaign VARCHAR(128) NULL COMMENT '营销活动' AFTER channel,
  ADD COLUMN utm_source VARCHAR(128) NULL COMMENT 'UTM来源' AFTER campaign,
  ADD COLUMN utm_medium VARCHAR(128) NULL COMMENT 'UTM媒介' AFTER utm_source,
  ADD COLUMN utm_campaign VARCHAR(128) NULL COMMENT 'UTM活动' AFTER utm_medium,
  ADD COLUMN utm_content VARCHAR(128) NULL COMMENT 'UTM内容' AFTER utm_campaign,
  ADD COLUMN utm_term VARCHAR(128) NULL COMMENT 'UTM关键词' AFTER utm_content,
  ADD INDEX idx_tenant_channel (tenant_id, channel);
