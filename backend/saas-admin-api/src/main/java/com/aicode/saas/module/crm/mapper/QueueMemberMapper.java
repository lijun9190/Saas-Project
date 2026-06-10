package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.QueueMember;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 队列成员容量 Mapper，负责 crm_queue_member 表的基础持久化。
 */
@Mapper
public interface QueueMemberMapper extends BaseMapper<QueueMember> {
}
