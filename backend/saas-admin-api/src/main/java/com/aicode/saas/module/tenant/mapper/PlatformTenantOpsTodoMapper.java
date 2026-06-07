package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.PlatformTenantOpsTodo;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 平台租户运营待办 Mapper，负责平台内部跟进待办的基础读写。
 */
@Mapper
public interface PlatformTenantOpsTodoMapper extends BaseMapper<PlatformTenantOpsTodo> {
}
