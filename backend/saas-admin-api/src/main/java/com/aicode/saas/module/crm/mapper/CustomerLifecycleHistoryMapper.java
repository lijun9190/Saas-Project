package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.CustomerLifecycleHistory;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 客户生命周期历史 Mapper，用于写入和查询客户生命周期变更时间线。
 */
@Mapper
public interface CustomerLifecycleHistoryMapper extends BaseMapper<CustomerLifecycleHistory> {
}
