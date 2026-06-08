package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.PilotTenantVersionHistory;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 试点租户版本升级历史 Mapper，负责保存租户版本升级流水。
 */
@Mapper
public interface PilotTenantVersionHistoryMapper extends BaseMapper<PilotTenantVersionHistory> {
}
