package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.CrmDataQualityTask;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * CRM 数据质量治理任务 Mapper，负责统一治理任务表基础读写。
 */
@Mapper
public interface CrmDataQualityTaskMapper extends BaseMapper<CrmDataQualityTask> {
}
