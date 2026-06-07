package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.TenantStageConfig;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 租户阶段配置 Mapper，负责阶段配置表的基础增删改查。
 */
@Mapper
public interface TenantStageConfigMapper extends BaseMapper<TenantStageConfig> {
}
