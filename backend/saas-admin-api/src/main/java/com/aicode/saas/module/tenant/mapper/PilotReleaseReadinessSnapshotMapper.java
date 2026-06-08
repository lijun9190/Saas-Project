package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.PilotReleaseReadinessSnapshot;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 试点发布前检查快照 Mapper，负责平台手动刷新准入摘要的持久化。
 */
@Mapper
public interface PilotReleaseReadinessSnapshotMapper extends BaseMapper<PilotReleaseReadinessSnapshot> {
}
