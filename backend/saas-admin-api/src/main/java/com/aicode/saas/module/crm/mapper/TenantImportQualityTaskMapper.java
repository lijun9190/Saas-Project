package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.TenantImportQualityTask;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 导入数据质量任务 Mapper，所有查询和更新必须附加租户边界。
 */
@Mapper
public interface TenantImportQualityTaskMapper extends BaseMapper<TenantImportQualityTask> {
}
