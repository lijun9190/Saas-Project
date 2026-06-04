package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.BusinessGoal;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 经营目标 Mapper，负责 crm_business_goal 表的基础读写。
 */
@Mapper
public interface BusinessGoalMapper extends BaseMapper<BusinessGoal> {
}
