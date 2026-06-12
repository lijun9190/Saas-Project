package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.BackgroundTaskMapper;
import com.aicode.saas.module.crm.model.BackgroundTask;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 统一后台任务服务，负责持久化任务、条件认领、恢复和租户隔离查询。
 */
@Service
public class BackgroundTaskService {
    private final ObjectProvider<BackgroundTaskMapper> taskMapperProvider;

    /**
     * 注入任务 Mapper，生产任务状态必须存入数据库。
     */
    @Autowired
    public BackgroundTaskService(ObjectProvider<BackgroundTaskMapper> taskMapperProvider) {
        this.taskMapperProvider = taskMapperProvider;
    }

    /**
     * 创建任务，幂等键存在时返回同租户同类型的既有任务。
     */
    public BackgroundTask create(Long tenantId, Long actorUserId, String taskType,
                                 String idempotencyKey, int maxRetries, LocalDateTime expiresAt) {
        BackgroundTaskMapper mapper = requireMapper();
        if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
            BackgroundTask existing = mapper.selectOne(new QueryWrapper<BackgroundTask>()
                    .eq("tenant_id", tenantId).eq("task_type", taskType)
                    .eq("idempotency_key", idempotencyKey.trim()));
            if (existing != null) {
                return existing;
            }
        }
        String taskId = taskType.replace('_', '-') + "-" + tenantId + "-"
                + UUID.randomUUID().toString().replace("-", "");
        BackgroundTask task = new BackgroundTask(taskId, taskType, tenantId, actorUserId,
                idempotencyKey, maxRetries, expiresAt);
        try {
            mapper.insert(task);
            return task;
        } catch (DuplicateKeyException ex) {
            if (idempotencyKey == null || idempotencyKey.trim().isEmpty()) {
                throw ex;
            }
            BackgroundTask existing = mapper.selectOne(new QueryWrapper<BackgroundTask>()
                    .eq("tenant_id", tenantId).eq("task_type", taskType)
                    .eq("idempotency_key", idempotencyKey.trim()));
            if (existing == null) {
                throw ex;
            }
            return existing;
        }
    }

    /**
     * 创建并立即完成同步任务，用于把已有同步流程纳入统一状态和异常摘要。
     */
    public BackgroundTask recordSuccess(Long tenantId, Long actorUserId, String taskType,
                                        String idempotencyKey, String summary, String content,
                                        String filename, LocalDateTime expiresAt) {
        BackgroundTask task = create(tenantId, actorUserId, taskType, idempotencyKey, 2, expiresAt);
        if (!"success".equals(task.getStatus())) {
            task.markSuccess(summary, content, filename);
            requireMapper().updateById(task);
        }
        return task;
    }

    /**
     * 创建并记录失败任务，异常原文会先做统一脱敏和长度限制。
     */
    public BackgroundTask recordFailure(Long tenantId, Long actorUserId, String taskType,
                                        String idempotencyKey, String failureSummary,
                                        LocalDateTime expiresAt) {
        BackgroundTask task = create(tenantId, actorUserId, taskType, idempotencyKey, 2, expiresAt);
        task.markFailed(sanitize(failureSummary));
        requireMapper().updateById(task);
        return task;
    }

    /**
     * 查询租户任务，普通成员只能查看本人任务。
     */
    public List<BackgroundTask> list(Long tenantId, Long actorUserId, String roleCode, String taskType) {
        QueryWrapper<BackgroundTask> query = new QueryWrapper<BackgroundTask>()
                .eq("tenant_id", tenantId).eq("task_type", taskType).orderByDesc("created_at");
        if (!canViewTenantTasks(roleCode)) {
            query.eq("actor_user_id", actorUserId);
        }
        return requireMapper().selectList(query);
    }

    /**
     * 按租户和任务标识读取任务，防止跨租户下载或人工重试。
     */
    public BackgroundTask requireTask(Long tenantId, String taskId) {
        BackgroundTask task = requireMapper().selectOne(new QueryWrapper<BackgroundTask>()
                .eq("tenant_id", tenantId).eq("task_id", taskId));
        if (task == null || !tenantId.equals(task.getTenantId())) {
            throw new IllegalArgumentException("后台任务不存在");
        }
        return task;
    }

    /**
     * 原子认领任务，返回是否成功获得执行权。
     */
    public boolean claim(String taskId, String node) {
        return requireMapper().claim(taskId, node, LocalDateTime.now()) == 1;
    }

    /**
     * 更新任务心跳和进度，只有当前认领节点可以成功。
     */
    public boolean heartbeat(String taskId, String node, int progress) {
        int safeProgress = Math.max(0, Math.min(99, progress));
        return requireMapper().heartbeat(taskId, node, safeProgress, LocalDateTime.now()) == 1;
    }

    /**
     * 回收超过心跳阈值的执行中任务。
     */
    public int recoverTimedOut(LocalDateTime threshold) {
        return requireMapper().recoverTimedOut(threshold, LocalDateTime.now());
    }

    /**
     * 人工重跑失败任务，超过有限重试上限时拒绝继续。
     */
    public void retryFailed(Long tenantId, String taskId) {
        if (requireMapper().retryFailed(tenantId, taskId, LocalDateTime.now()) != 1) {
            throw new IllegalStateException("任务当前不可重试或已达到重试上限");
        }
    }

    private boolean canViewTenantTasks(String roleCode) {
        return "tenant_admin".equals(roleCode) || "tenant_manager".equals(roleCode)
                || "owner".equals(roleCode) || "admin".equals(roleCode);
    }

    private String sanitize(String value) {
        String text = value == null ? "后台任务执行失败" : value;
        text = text.replaceAll("(?i)(token|password|apiKey|secret)\\s*[:=]\\s*[^\\s,;]+", "$1=[已脱敏]");
        return text.length() <= 500 ? text : text.substring(0, 500);
    }

    private BackgroundTaskMapper requireMapper() {
        BackgroundTaskMapper mapper = taskMapperProvider == null ? null : taskMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("后台任务持久化组件不可用");
        }
        return mapper;
    }
}
