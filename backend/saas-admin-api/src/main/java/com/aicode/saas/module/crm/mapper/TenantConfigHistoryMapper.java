package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.TenantConfigHistory;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 租户配置历史 Mapper，提供配置恢复和历史查看的数据访问入口。
 */
@Mapper
public interface TenantConfigHistoryMapper extends BaseMapper<TenantConfigHistory> {
}
