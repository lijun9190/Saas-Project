package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.BackgroundTask;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

/**
 * 统一后台任务 Mapper，提供数据库条件认领、心跳和超时回收能力。
 */
public interface BackgroundTaskMapper extends BaseMapper<BackgroundTask> {

    /**
     * 原子认领待执行或待重试任务，确保多实例只有一个节点获得执行权。
     */
    @Update("UPDATE system_background_task SET status='running', claim_node=#{node}, claimed_at=#{now}, "
            + "heartbeat_at=#{now}, updated_at=#{now} WHERE task_id=#{taskId} "
            + "AND status IN ('pending','retry_pending') AND available_at <= #{now}")
    int claim(@Param("taskId") String taskId, @Param("node") String node, @Param("now") LocalDateTime now);

    /**
     * 更新当前认领节点心跳，其他节点不能替代写入。
     */
    @Update("UPDATE system_background_task SET heartbeat_at=#{now}, progress=#{progress}, updated_at=#{now} "
            + "WHERE task_id=#{taskId} AND status='running' AND claim_node=#{node}")
    int heartbeat(@Param("taskId") String taskId, @Param("node") String node,
                  @Param("progress") Integer progress, @Param("now") LocalDateTime now);

    /**
     * 回收心跳超时任务，在重试上限内进入待重试，超过上限则明确失败。
     */
    @Update("UPDATE system_background_task SET "
            + "status=CASE WHEN retry_count < max_retries THEN 'retry_pending' ELSE 'failed' END, "
            + "retry_count=retry_count+1, claim_node=NULL, claimed_at=NULL, heartbeat_at=NULL, "
            + "failure_summary='执行节点心跳超时', available_at=#{now}, updated_at=#{now}, "
            + "finished_at=CASE WHEN retry_count >= max_retries THEN #{now} ELSE NULL END "
            + "WHERE status='running' AND heartbeat_at < #{threshold}")
    int recoverTimedOut(@Param("threshold") LocalDateTime threshold, @Param("now") LocalDateTime now);

    /**
     * 允许人工将失败任务重新置为待执行，但仍受最大重试次数约束。
     */
    @Update("UPDATE system_background_task SET status='retry_pending', retry_count=retry_count+1, "
            + "failure_summary=NULL, claim_node=NULL, claimed_at=NULL, heartbeat_at=NULL, "
            + "available_at=#{now}, updated_at=#{now}, finished_at=NULL "
            + "WHERE tenant_id=#{tenantId} AND task_id=#{taskId} AND status='failed' "
            + "AND retry_count < max_retries")
    int retryFailed(@Param("tenantId") Long tenantId, @Param("taskId") String taskId,
                    @Param("now") LocalDateTime now);
}
