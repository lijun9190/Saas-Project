package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.Campaign;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * Campaign Mapper，负责站内营销活动对象的基础持久化。
 */
@Mapper
public interface CampaignMapper extends BaseMapper<Campaign> {
}
