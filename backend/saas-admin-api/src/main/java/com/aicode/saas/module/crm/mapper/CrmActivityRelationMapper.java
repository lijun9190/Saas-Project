package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.CrmActivityRelation;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * CRM 活动关联对象 Mapper，负责 crm_activity_relation 表的基础增删改查。
 */
@Mapper
public interface CrmActivityRelationMapper extends BaseMapper<CrmActivityRelation> {
}
