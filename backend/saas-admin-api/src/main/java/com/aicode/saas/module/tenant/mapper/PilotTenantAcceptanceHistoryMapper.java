package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.PilotTenantAcceptanceHistory;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 试点租户验收状态历史 Mapper，负责保存每次验收状态流转记录。
 */
@Mapper
public interface PilotTenantAcceptanceHistoryMapper extends BaseMapper<PilotTenantAcceptanceHistory> {
}
