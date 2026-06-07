package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.TenantImportBatch;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 租户导入批次 Mapper，批次查询和更新必须绑定租户与任务边界。
 */
@Mapper
public interface TenantImportBatchMapper extends BaseMapper<TenantImportBatch> {
}
