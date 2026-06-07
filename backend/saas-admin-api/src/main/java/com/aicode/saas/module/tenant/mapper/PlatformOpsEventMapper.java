package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.PlatformOpsEvent;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 平台异常事件 Mapper，负责平台侧聚合异常事件的基础读写。
 */
@Mapper
public interface PlatformOpsEventMapper extends BaseMapper<PlatformOpsEvent> {
}
