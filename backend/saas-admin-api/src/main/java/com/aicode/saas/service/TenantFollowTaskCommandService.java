package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.TenantCrmSettingMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.TenantCrmSetting;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户跟进任务命令服务，负责当前租户手动任务创建和任务完成、延期、关闭、重开等状态流转。
 */
@Service
public class TenantFollowTaskCommandService {
    private static final int DEFAULT_DUE_SOON_TASK_HOURS = 24;

    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private FollowTaskMapper followTaskMapper;
    private TenantCrmSettingMapper tenantCrmSettingMapper;
    private TenantActivitySyncService tenantActivitySyncService;

    /**
     * 注入跟进任务命令所需 Mapper，所有任务写操作都基于服务端可信租户和当前登录用户完成。
     */
    @Autowired
    public TenantFollowTaskCommandService(ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                          ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                          ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                          ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 提供旧门面手动构造入口，跟进任务 Mapper 由门面可选字段直接传入。
     */
    public TenantFollowTaskCommandService(FollowTaskMapper followTaskMapper,
                                          ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                          ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                          ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this((ObjectProvider<FollowTaskMapper>) null, tenantMemberMapperProvider,
                userAccountMapperProvider, auditLogMapperProvider);
        this.followTaskMapper = followTaskMapper;
    }

    /**
     * 注入租户 CRM 设置 Mapper，用于任务返回字段计算临近截止优先级。
     */
    @Autowired(required = false)
    public void setTenantCrmSettingMapper(TenantCrmSettingMapper tenantCrmSettingMapper) {
        this.tenantCrmSettingMapper = tenantCrmSettingMapper;
    }

    /**
     * 注入统一活动同步服务，跟进任务创建和状态流转后进入活动队列。
     */
    @Autowired(required = false)
    public void setTenantActivitySyncService(TenantActivitySyncService tenantActivitySyncService) {
        this.tenantActivitySyncService = tenantActivitySyncService;
    }

    /**
     * 创建独立跟进任务，租户来自登录态，普通销售只能给自己创建任务。
     */
    public Map<String, Object> createTenantFollowTask(Long tenantId, Long actorUserId,
                                                      String roleCode, Map<String, Object> body) {
        String sourceType = normalizeFollowTaskSourceType(body.get("sourceType"));
        Long sourceId = "manual".equals(sourceType) ? null : optionalLongValue(body.get("sourceId"), null);
        String title = stringValue(body.get("title"), "任务标题不能为空");
        String content = optionalString(body.get("content"));
        LocalDateTime dueAt = optionalLocalDateTime(body.get("dueAt"), "截止时间格式无效");
        if (dueAt == null) {
            throw new IllegalArgumentException("截止时间不能为空");
        }
        Long ownerUserId = optionalLongValue(body.get("ownerUserId"), actorUserId);
        if (!canReadAllCrm(roleCode)) {
            // 普通销售只能为自己创建跟进任务，避免通过 ownerUserId 伪造团队任务。
            ownerUserId = actorUserId;
        }
        ensureAssignableTenantMember(tenantId, ownerUserId);
        FollowTask task = new FollowTask(null, tenantId, ownerUserId, sourceType, sourceId, title, content, dueAt);
        requireFollowTaskMapper().insert(task);
        syncFollowTask(task, actorUserId);
        writeTenantAuditLog(tenantId, actorUserId, "follow_task.created",
                "新增跟进任务 " + title + "，负责人=" + ownerUserId);
        return followTaskRow(task);
    }

    /**
     * 完成当前租户内的跟进任务，完成范围同时受租户和负责人数据权限限制。
     */
    public Map<String, Object> completeTenantFollowTask(Long tenantId, Long actorUserId,
                                                        String roleCode, Long taskId) {
        FollowTask task = loadTenantFollowTaskForRead(requireFollowTaskMapper(), tenantId, taskId, actorUserId, roleCode);
        if (!"completed".equals(task.getStatus())) {
            task.complete(LocalDateTime.now());
            updateTenantFollowTaskWithinTenant(requireFollowTaskMapper(), tenantId, task);
            syncFollowTask(task, actorUserId);
            writeTenantAuditLog(tenantId, actorUserId, "follow_task.completed",
                    "完成跟进任务 " + taskId + "，标题=" + task.getTitle());
        }
        return followTaskRow(task);
    }

    /**
     * 延期当前租户跟进任务，延期只接受明确的新截止时间，并保持任务处于待完成状态。
     */
    public Map<String, Object> postponeTenantFollowTask(Long tenantId, Long actorUserId,
                                                        String roleCode, Long taskId, Map<String, Object> body) {
        FollowTask task = loadTenantFollowTaskForRead(requireFollowTaskMapper(), tenantId, taskId, actorUserId, roleCode);
        LocalDateTime dueAt = optionalLocalDateTime(body.get("dueAt"), "截止时间格式无效");
        if (dueAt == null) {
            throw new IllegalArgumentException("截止时间不能为空");
        }
        if (dueAt.isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("延期时间不能早于当前时间");
        }
        task.postpone(dueAt, LocalDateTime.now());
        updateTenantFollowTaskWithinTenant(requireFollowTaskMapper(), tenantId, task);
        syncFollowTask(task, actorUserId);
        writeTenantAuditLog(tenantId, actorUserId, "follow_task.postponed",
                "延期跟进任务 " + taskId + "，新截止时间=" + dueAt);
        return followTaskRow(task);
    }

    /**
     * 关闭当前租户跟进任务，关闭后不再计入今日待办和逾期风险。
     */
    public Map<String, Object> closeTenantFollowTask(Long tenantId, Long actorUserId,
                                                     String roleCode, Long taskId) {
        FollowTask task = loadTenantFollowTaskForRead(requireFollowTaskMapper(), tenantId, taskId, actorUserId, roleCode);
        if (!"closed".equals(task.getStatus())) {
            task.close(LocalDateTime.now());
            updateTenantFollowTaskWithinTenant(requireFollowTaskMapper(), tenantId, task);
            syncFollowTask(task, actorUserId);
            writeTenantAuditLog(tenantId, actorUserId, "follow_task.closed",
                    "关闭跟进任务 " + taskId + "，标题=" + task.getTitle());
        }
        return followTaskRow(task);
    }

    /**
     * 重开当前租户跟进任务，重新进入 pending 状态并清理完成时间。
     */
    public Map<String, Object> reopenTenantFollowTask(Long tenantId, Long actorUserId,
                                                      String roleCode, Long taskId) {
        FollowTask task = loadTenantFollowTaskForRead(requireFollowTaskMapper(), tenantId, taskId, actorUserId, roleCode);
        if (!"pending".equals(task.getStatus())) {
            task.reopen(LocalDateTime.now());
            updateTenantFollowTaskWithinTenant(requireFollowTaskMapper(), tenantId, task);
            syncFollowTask(task, actorUserId);
            writeTenantAuditLog(tenantId, actorUserId, "follow_task.reopened",
                    "重开跟进任务 " + taskId + "，标题=" + task.getTitle());
        }
        return followTaskRow(task);
    }

    /**
     * 按最小 CRM 数据权限读取跟进任务，普通销售只能完成本人任务。
     */
    private FollowTask loadTenantFollowTaskForRead(FollowTaskMapper mapper, Long tenantId, Long taskId,
                                                   Long currentUserId, String roleCode) {
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        QueryWrapper<FollowTask> query = tenantScope(tenantId).followTaskQuery().eq("id", taskId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        FollowTask task = mapper.selectOne(query);
        if (task == null) {
            throw new IllegalArgumentException("跟进任务不存在或不属于当前企业");
        }
        ensureCrmOwnerReadable(task.getOwnerUserId(), currentUserId, roleCode);
        return task;
    }

    /**
     * 按当前租户和跟进任务编号执行任务更新，避免状态变更最终退化为只按主键更新。
     */
    private void updateTenantFollowTaskWithinTenant(FollowTaskMapper mapper, Long tenantId, FollowTask task) {
        mapper.update(task, tenantScope(tenantId).followTaskQuery().eq("id", task.getId()));
    }

    /**
     * 同步跟进任务活动，组件缺失时保持原任务命令流程兼容。
     */
    private void syncFollowTask(FollowTask task, Long actorUserId) {
        if (tenantActivitySyncService != null) {
            tenantActivitySyncService.syncFollowTask(task, actorUserId);
        }
    }

    /**
     * 校验跟进任务负责人必须是当前租户内 active 成员，避免把任务分配给停用或外部账号。
     */
    private void ensureAssignableTenantMember(Long tenantId, Long ownerUserId) {
        TenantMember member = requireTenantMemberMapper().selectOne(tenantScope(tenantId).tenantMemberQuery()
                .eq("user_id", ownerUserId));
        if (member == null) {
            throw new IllegalArgumentException("负责人不存在或不属于当前企业");
        }
        if (!"active".equals(member.getStatus())) {
            throw new IllegalStateException("负责人不可用");
        }
        UserAccount account = loadUserAccount(ownerUserId);
        if (account == null || !"active".equals(account.getStatus())) {
            throw new IllegalStateException("负责人账号不可用");
        }
    }

    /**
     * 计算 CRM 读取负责人范围：owner/admin 可使用请求筛选，其他租户角色只能使用当前登录用户编号。
     */
    private Long effectiveCrmOwnerScope(Long currentUserId, String roleCode, Long requestedOwnerUserId) {
        if (canReadAllCrm(roleCode)) {
            return requestedOwnerUserId;
        }
        return currentUserId;
    }

    /**
     * 判断当前租户角色是否拥有 CRM 全量读取范围，现阶段仅开放给 owner 和 admin。
     */
    private boolean canReadAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode);
    }

    /**
     * 对已加载实体再做负责人校验，避免异常 Mapper 或测试桩返回了不符合查询条件的数据。
     */
    private void ensureCrmOwnerReadable(Long ownerUserId, Long currentUserId, String roleCode) {
        if (canReadAllCrm(roleCode)) {
            return;
        }
        if (currentUserId == null || ownerUserId == null || !currentUserId.equals(ownerUserId)) {
            throw new IllegalStateException("无权读取该 CRM 数据");
        }
    }

    /**
     * 将跟进任务转换为销售工作台展示字段，并计算是否已经逾期。
     */
    private Map<String, Object> followTaskRow(FollowTask task) {
        boolean overdue = "pending".equals(task.getStatus())
                && task.getDueAt() != null
                && task.getDueAt().isBefore(LocalDate.now().atStartOfDay());
        List<String> priorityReasons = followTaskPriorityReasons(task, overdue);
        int priorityScore = followTaskPriorityScore(task, overdue, priorityReasons);
        return row(
                "id", task.getId(),
                "tenantId", task.getTenantId(),
                "ownerUserId", task.getOwnerUserId(),
                "ownerName", actorName(task.getOwnerUserId()),
                "sourceType", task.getSourceType(),
                "sourceId", task.getSourceId(),
                "title", task.getTitle(),
                "name", task.getTitle(),
                "content", task.getContent(),
                "dueAt", task.getDueAt(),
                "status", task.getStatus(),
                "completedAt", task.getCompletedAt(),
                "overdue", overdue,
                "priorityScore", priorityScore,
                "priorityLevel", followTaskPriorityLevel(priorityScore),
                "priorityName", followTaskPriorityName(priorityScore),
                "priorityReasons", priorityReasons
        );
    }

    /**
     * 生成任务优先级原因，先使用已有任务字段识别逾期、高评分、重点客户和近期截止，不额外扩大数据读取范围。
     */
    private List<String> followTaskPriorityReasons(FollowTask task, boolean overdue) {
        List<String> reasons = new ArrayList<>();
        if (!"pending".equals(task.getStatus())) {
            return reasons;
        }
        if (overdue) {
            reasons.add("任务已逾期");
        }
        String text = ((task.getTitle() == null ? "" : task.getTitle()) + " "
                + (task.getContent() == null ? "" : task.getContent())).trim();
        if (text.contains("重点客户") || text.contains("高优先级") || text.contains("客户评分")) {
            reasons.add("高评分或重点客户");
        }
        if ("opportunity".equals(task.getSourceType())) {
            reasons.add("商机跟进");
        }
        if (isDueSoonTask(task)) {
            reasons.add("临近截止");
        }
        return reasons;
    }

    /**
     * 根据租户提醒规则判断未完成任务是否临近截止，配置来自服务端租户 CRM 设置。
     */
    private boolean isDueSoonTask(FollowTask task) {
        if (task.getDueAt() == null) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        int dueSoonTaskHours = safeDueSoonTaskHours(loadTenantCrmSetting(task.getTenantId()));
        return !task.getDueAt().isBefore(now) && !task.getDueAt().isAfter(now.plusHours(dueSoonTaskHours));
    }

    /**
     * 计算任务优先级分数，逾期最高，其次是高评分/重点客户、商机跟进和今日截止。
     */
    private int followTaskPriorityScore(FollowTask task, boolean overdue, List<String> priorityReasons) {
        if (!"pending".equals(task.getStatus())) {
            return 0;
        }
        int score = 10;
        if (overdue) {
            score = Math.max(score, 100);
        }
        if (priorityReasons.contains("高评分或重点客户")) {
            score = Math.max(score, 80);
        }
        if (priorityReasons.contains("商机跟进")) {
            score = Math.max(score, 60);
        }
        if (priorityReasons.contains("临近截止")) {
            score = Math.max(score, 50);
        }
        return score;
    }

    /**
     * 将优先级分数转换为稳定枚举，前端只负责展示，不重新判断业务规则。
     */
    private String followTaskPriorityLevel(int score) {
        if (score >= 100) {
            return "urgent";
        }
        if (score >= 70) {
            return "high";
        }
        if (score >= 40) {
            return "medium";
        }
        return "normal";
    }

    /**
     * 将任务优先级转换为中文展示名，避免各页面重复维护文案。
     */
    private String followTaskPriorityName(int score) {
        if (score >= 100) {
            return "最高";
        }
        if (score >= 70) {
            return "高";
        }
        if (score >= 40) {
            return "中";
        }
        return "普通";
    }

    /**
     * 读取租户 CRM 设置，数据库不可用时返回内存默认对象，避免任务状态接口因配置表缺失中断。
     */
    private TenantCrmSetting loadTenantCrmSetting(Long tenantId) {
        if (tenantCrmSettingMapper == null) {
            return defaultTenantCrmSetting(tenantId);
        }
        try {
            TenantCrmSetting setting = tenantCrmSettingMapper.selectOne(tenantScope(tenantId).tenantCrmSettingQuery());
            return setting == null ? defaultTenantCrmSetting(tenantId) : setting;
        } catch (RuntimeException ex) {
            // CRM 设置不能阻断任务状态流转，异常时保留默认临近截止阈值。
            return defaultTenantCrmSetting(tenantId);
        }
    }

    /**
     * 构造跟进任务所需的默认 CRM 设置，当前只使用临近截止小时数。
     */
    private TenantCrmSetting defaultTenantCrmSetting(Long tenantId) {
        return new TenantCrmSetting(null, tenantId, null, 0L,
                DEFAULT_DUE_SOON_TASK_HOURS, null, null);
    }

    /**
     * 读取临近任务提醒小时数，兼容历史配置行缺少新字段的情况。
     */
    private int safeDueSoonTaskHours(TenantCrmSetting setting) {
        return setting.getDueSoonTaskHours() == null
                ? DEFAULT_DUE_SOON_TASK_HOURS
                : setting.getDueSoonTaskHours();
    }

    /**
     * 规范化跟进任务来源对象，manual 任务不接受前端 sourceId 作为业务归属。
     */
    private String normalizeFollowTaskSourceType(Object value) {
        String sourceType = optionalString(value);
        if (sourceType == null) {
            return "manual";
        }
        if ("lead".equals(sourceType) || "customer".equals(sourceType)
                || "opportunity".equals(sourceType) || "manual".equals(sourceType)) {
            return sourceType;
        }
        throw new IllegalArgumentException("跟进任务来源只能是 lead、customer、opportunity 或 manual");
    }

    /**
     * 获取跟进任务 Mapper，任务命令必须真实写入跟进任务表。
     */
    private FollowTaskMapper requireFollowTaskMapper() {
        FollowTaskMapper mapper = followTaskMapper;
        if (mapper == null && followTaskMapperProvider != null) {
            mapper = followTaskMapperProvider.getIfAvailable();
        }
        if (mapper == null) {
            throw new IllegalStateException("跟进任务组件不可用");
        }
        return mapper;
    }

    /**
     * 获取成员 Mapper，负责人校验必须真实读取租户成员关系。
     */
    private TenantMemberMapper requireTenantMemberMapper() {
        TenantMemberMapper tenantMemberMapper = tenantMemberMapperProvider.getIfAvailable();
        if (tenantMemberMapper == null) {
            throw new IllegalStateException("成员查询组件不可用");
        }
        return tenantMemberMapper;
    }

    /**
     * 查询用户账号基础信息，调用方只使用姓名和启停状态等非敏感字段。
     */
    private UserAccount loadUserAccount(Long userId) {
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null || userId == null) {
            return null;
        }
        return userAccountMapper.selectById(userId);
    }

    /**
     * 查询操作者或负责人姓名，账号缺失时保留用户编号便于排查数据。
     */
    private String actorName(Long userId) {
        UserAccount account = loadUserAccount(userId);
        return account == null ? "用户-" + userId : account.getName();
    }

    /**
     * 写入租户侧关键动作审计日志，Mapper 缺失时保持静默兼容无数据库测试场景。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 创建当前租户的查询工厂，CRM 读写入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 读取必填文本参数并做基础清洗，避免空标题写入 CRM 核心表。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null，便于数据库表达未填写。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取必填数字参数，供负责人和任务编号等服务端可信业务动作使用。
     */
    private Long longValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取可选数字参数，未传值时使用服务端默认编号，避免前端必须传入当前操作者编号。
     */
    private Long optionalLongValue(Object value, Long defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        return longValue(value, "编号格式无效");
    }

    /**
     * 读取可选日期时间，任务截止时间用于今日待办和逾期统计。
     */
    private LocalDateTime optionalLocalDateTime(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            if (text.length() == 10) {
                return LocalDate.parse(text).atStartOfDay();
            }
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 按顺序构造接口返回行，保持旧控制台接口字段顺序稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
