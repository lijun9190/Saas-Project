package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.PlatformTenantDeliveryStatus;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 平台租户交付状态 Mapper，负责当前交付状态的持久化读写。
 */
@Mapper
public interface PlatformTenantDeliveryStatusMapper extends BaseMapper<PlatformTenantDeliveryStatus> {
}
