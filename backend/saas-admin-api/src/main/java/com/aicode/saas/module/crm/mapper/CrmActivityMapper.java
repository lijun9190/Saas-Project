package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.CrmActivity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * CRM 统一活动 Mapper，负责 crm_activity 表的基础增删改查。
 */
@Mapper
public interface CrmActivityMapper extends BaseMapper<CrmActivity> {
}
