package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.PilotReleaseVersion;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 试点版本发布记录 Mapper，负责版本发布记录的持久化读写。
 */
@Mapper
public interface PilotReleaseVersionMapper extends BaseMapper<PilotReleaseVersion> {
}
