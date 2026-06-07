package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.PlatformTenantOpsNote;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 平台租户运营备注 Mapper，负责平台侧备注的基础读写。
 */
@Mapper
public interface PlatformTenantOpsNoteMapper extends BaseMapper<PlatformTenantOpsNote> {
}
