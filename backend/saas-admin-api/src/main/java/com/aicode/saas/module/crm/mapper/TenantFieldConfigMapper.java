package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.TenantFieldConfig;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 租户字段显示配置 Mapper，负责列表字段显隐排序配置的基础读写。
 */
@Mapper
public interface TenantFieldConfigMapper extends BaseMapper<TenantFieldConfig> {
}
