package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.TenantLeadForm;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 租户公开线索表单 Mapper，负责公开表单 key 配置的基础读写。
 */
@Mapper
public interface TenantLeadFormMapper extends BaseMapper<TenantLeadForm> {
}
