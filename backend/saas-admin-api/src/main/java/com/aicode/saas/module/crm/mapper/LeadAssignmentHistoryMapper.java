package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.LeadAssignmentHistory;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 线索负责人变更历史 Mapper，负责 crm_lead_assignment_history 表的基础增删改查。
 */
@Mapper
public interface LeadAssignmentHistoryMapper extends BaseMapper<LeadAssignmentHistory> {
}
