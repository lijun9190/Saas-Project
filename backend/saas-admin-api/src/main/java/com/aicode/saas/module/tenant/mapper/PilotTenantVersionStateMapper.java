package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.PilotTenantVersionState;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 试点租户当前版本 Mapper，负责查询和更新每个租户的当前试点版本。
 */
@Mapper
public interface PilotTenantVersionStateMapper extends BaseMapper<PilotTenantVersionState> {
}
