package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.PilotRegressionChecklistItem;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 试点发布回归清单项 Mapper，负责按租户和版本读写清单项。
 */
@Mapper
public interface PilotRegressionChecklistItemMapper extends BaseMapper<PilotRegressionChecklistItem> {
}
