package com.aicode.saas.module.billing.mapper;

import com.aicode.saas.module.billing.model.EntitlementUsage;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * 权益使用记录 Mapper，负责按租户、功能和月份累计套餐权益消耗。
 */
public interface EntitlementUsageMapper extends BaseMapper<EntitlementUsage> {
}
