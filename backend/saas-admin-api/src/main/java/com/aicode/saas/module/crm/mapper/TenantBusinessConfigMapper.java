package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.TenantBusinessConfig;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 租户业务配置 Mapper，负责配置中心基础配置的增删改查。
 */
@Mapper
public interface TenantBusinessConfigMapper extends BaseMapper<TenantBusinessConfig> {
}
