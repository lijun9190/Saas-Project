package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.FollowTask;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 跟进任务 Mapper，负责 crm_follow_task 表的基础增删改查。
 */
@Mapper
public interface FollowTaskMapper extends BaseMapper<FollowTask> {
}
