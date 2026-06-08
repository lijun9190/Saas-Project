package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.PilotTenantAcceptanceState;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 试点租户验收状态 Mapper，负责读写每个租户当前验收状态。
 */
@Mapper
public interface PilotTenantAcceptanceStateMapper extends BaseMapper<PilotTenantAcceptanceState> {
}
