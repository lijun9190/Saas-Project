package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.TenantCrmSetting;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 租户 CRM 设置 Mapper，负责 crm_tenant_setting 表的基础读写。
 */
@Mapper
public interface TenantCrmSettingMapper extends BaseMapper<TenantCrmSetting> {
}
