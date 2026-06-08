package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.PilotIssue;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 试点问题记录 Mapper，负责问题记录的持久化读写。
 */
@Mapper
public interface PilotIssueMapper extends BaseMapper<PilotIssue> {
}
