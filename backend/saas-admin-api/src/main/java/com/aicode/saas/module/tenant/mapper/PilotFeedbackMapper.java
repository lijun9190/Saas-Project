package com.aicode.saas.module.tenant.mapper;

import com.aicode.saas.module.tenant.model.PilotFeedback;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 试点客户反馈 Mapper，负责反馈记录的持久化读写。
 */
@Mapper
public interface PilotFeedbackMapper extends BaseMapper<PilotFeedback> {
}
