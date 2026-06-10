package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.TenantImportJob;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 租户导入任务 Mapper，调用方必须附加租户条件避免跨租户读取导入记录。
 */
@Mapper
public interface TenantImportJobMapper extends BaseMapper<TenantImportJob> {

    /**
     * 原子抢占预检通过任务，只有首个请求能把任务推进到导入中。
     */
    @Update("UPDATE crm_import_job SET status = 'importing', import_result_json = #{resultJson} "
            + "WHERE tenant_id = #{tenantId} AND id = #{jobId} AND status = 'preview_passed'")
    int claimImportExecution(@Param("tenantId") Long tenantId,
                             @Param("jobId") Long jobId,
                             @Param("resultJson") String resultJson);
}
