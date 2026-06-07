package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.PlatformTenantDeliveryStatusHistory;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 平台租户交付状态历史 Mapper，负责交付状态流转记录查询和写入。
 */
@Mapper
public interface PlatformTenantDeliveryStatusHistoryMapper extends BaseMapper<PlatformTenantDeliveryStatusHistory> {
}
