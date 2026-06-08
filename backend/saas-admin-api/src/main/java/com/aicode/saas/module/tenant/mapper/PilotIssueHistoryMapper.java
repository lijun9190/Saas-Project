package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.PilotIssueHistory;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 试点问题处理历史 Mapper，负责状态流转历史的持久化读写。
 */
@Mapper
public interface PilotIssueHistoryMapper extends BaseMapper<PilotIssueHistory> {
}
