package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.LeadQueue;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 线索队列 Mapper，负责 crm_lead_queue 表的基础持久化。
 */
@Mapper
public interface LeadQueueMapper extends BaseMapper<LeadQueue> {
}
