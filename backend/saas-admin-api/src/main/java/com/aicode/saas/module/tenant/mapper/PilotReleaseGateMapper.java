package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.PilotReleaseGate;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 试点发布门禁 Mapper，负责租户准商业试点准入项的持久化读写。
 */
@Mapper
public interface PilotReleaseGateMapper extends BaseMapper<PilotReleaseGate> {
}
