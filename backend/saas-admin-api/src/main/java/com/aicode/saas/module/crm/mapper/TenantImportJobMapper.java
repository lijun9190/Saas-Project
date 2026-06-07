package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.TenantImportJob;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 租户导入任务 Mapper，调用方必须附加租户条件避免跨租户读取导入记录。
 */
@Mapper
public interface TenantImportJobMapper extends BaseMapper<TenantImportJob> {
}
