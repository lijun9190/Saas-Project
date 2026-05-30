package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.TenantCrmSettingMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.TenantCrmSetting;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户跟进任务查询服务，负责当前租户待办、逾期、完成和关闭任务列表读取及优先级排序。
 */
@Service
public class TenantFollowTaskQueryService {
    private static final int DEFAULT_DUE_SOON_TASK_HOURS = 24;

    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private TenantCrmSettingMapper tenantCrmSettingMapper;
    private ObjectProvider<RbacPermissionService> rbacPermissionServiceProvider;
    private ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider;

    /**
     * 注入跟进任务查询依赖，任务列表必须始终从服务端租户和当前角色范围构造查询条件。
     */
    @Autowired
    public TenantFollowTaskQueryService(ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                        ObjectProvider<UserAccountMapper> userAccountMapperProvider) {
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
    }

    /**
     * 注入租户 CRM 设置 Mapper，用于计算临近截止任务优先级。
     */
    @Autowired(required = false)
    public void setTenantCrmSettingMapper(TenantCrmSettingMapper tenantCrmSettingMapper) {
        this.tenantCrmSettingMapper = tenantCrmSettingMapper;
    }

    /**
     * 注入 CRM 数据范围依赖，跟进任务列表必须按角色数据范围收敛负责人集合。
     */
    @Autowired(required = false)
    public void setDataScopeDependencies(ObjectProvider<RbacPermissionService> rbacPermissionServiceProvider,
                                         ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                         ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider) {
        this.rbacPermissionServiceProvider = rbacPermissionServiceProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.tenantDepartmentMapperProvider = tenantDepartmentMapperProvider;
    }

    /**
     * 查询当前租户跟进任务，普通销售只能读取本人任务，owner/admin 可按负责人筛选团队任务。
     */
    public List<Map<String, Object>> tenantFollowTasks(Long tenantId, Long currentUserId, String roleCode,
                                                       String scope, Long ownerUserId) {
        QueryWrapper<FollowTask> query = tenantFollowTaskQuery(tenantId, scope,
                effectiveCrmOwnerScope(tenantId, currentUserId, roleCode, ownerUserId));
        List<FollowTask> tasks = requireFollowTaskMapper().selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (FollowTask task : tasks) {
            rows.add(followTaskRow(task));
        }
        rows.sort(this::compareFollowTaskPriority);
        return rows;
    }

    /**
     * 构造跟进任务查询条件，任务列表必须始终绑定租户、状态范围和最小负责人数据权限。
     */
    private QueryWrapper<FollowTask> tenantFollowTaskQuery(Long tenantId, String scope, List<Long> ownerUserIds) {
        QueryWrapper<FollowTask> query = tenantScope(tenantId).followTaskQueryWithOwners(ownerUserIds);
        String normalizedScope = normalizeFollowTaskScope(scope);
        LocalDate today = LocalDate.now();
        if ("completed".equals(normalizedScope)) {
            query.eq("status", "completed");
        } else if ("closed".equals(normalizedScope)) {
            query.eq("status", "closed");
        } else {
            query.eq("status", "pending");
            if ("today".equals(normalizedScope)) {
                query.le("due_at", today.plusDays(1).atStartOfDay());
            }
            if ("overdue".equals(normalizedScope)) {
                query.lt("due_at", today.atStartOfDay());
            }
        }
        return query.orderByAsc("due_at");
    }

    /**
     * 计算 CRM 读取负责人范围：owner/admin 可使用请求筛选，其他租户角色只能使用当前登录用户编号。
     */
    private List<Long> effectiveCrmOwnerScope(Long tenantId, Long currentUserId, String roleCode,
                                              Long requestedOwnerUserId) {
        return new CrmDataScopeResolver(rbacPermissionServiceProvider, tenantMemberMapperProvider,
                tenantDepartmentMapperProvider)
                .readableOwnerUserIds(tenantId, currentUserId, roleCode, requestedOwnerUserId);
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
     * 按服务端计算的任务优先级排序，分数越高越靠前，同级任务再按截止时间由近到远排列。
     */
    private int compareFollowTaskPriority(Map<String, Object> left, Map<String, Object> right) {
        int leftScore = intValue(left.get("priorityScore"), "任务优先级分数无效");
        int rightScore = intValue(right.get("priorityScore"), "任务优先级分数无效");
        if (leftScore != rightScore) {
            return Integer.compare(rightScore, leftScore);
        }
        LocalDateTime leftDueAt = (LocalDateTime) left.get("dueAt");
        LocalDateTime rightDueAt = (LocalDateTime) right.get("dueAt");
        if (leftDueAt == null && rightDueAt == null) {
            return 0;
        }
        if (leftDueAt == null) {
            return 1;
        }
        if (rightDueAt == null) {
            return -1;
        }
        return leftDueAt.compareTo(rightDueAt);
    }

    /**
     * 生成任务优先级原因，先使用已有任务字段识别逾期、高评分、重点客户和近期截止。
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
     * 根据租户提醒规则判断未完成任务是否临近截止，配置读取失败时使用默认 24 小时。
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
     * 计算任务优先级分数，逾期最高，其次是高评分/重点客户、商机跟进和临近截止。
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
     * 读取租户 CRM 设置，数据库不可用时返回内存默认对象，避免任务列表因配置表缺失中断。
     */
    private TenantCrmSetting loadTenantCrmSetting(Long tenantId) {
        if (tenantCrmSettingMapper == null) {
            return defaultTenantCrmSetting(tenantId);
        }
        try {
            TenantCrmSetting setting = tenantCrmSettingMapper.selectOne(tenantScope(tenantId).tenantCrmSettingQuery());
            return setting == null ? defaultTenantCrmSetting(tenantId) : setting;
        } catch (RuntimeException ex) {
            // CRM 设置不能阻断任务列表读取，异常时保留默认临近截止阈值。
            return defaultTenantCrmSetting(tenantId);
        }
    }

    /**
     * 构造默认 CRM 设置对象，用于配置缺失时保持任务优先级计算稳定。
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
     * 规范化跟进任务列表范围，今日任务包含今天及以前未完成任务，逾期和已完成可单独查看。
     */
    private String normalizeFollowTaskScope(String value) {
        String scope = optionalString(value);
        if (scope == null) {
            return "today";
        }
        if ("today".equals(scope) || "overdue".equals(scope) || "completed".equals(scope)
                || "pending".equals(scope) || "closed".equals(scope)) {
            return scope;
        }
        throw new IllegalArgumentException("跟进任务范围只能是 today、overdue、completed、closed 或 pending");
    }

    /**
     * 查询负责人姓名，账号缺失时保留用户编号便于排查数据。
     */
    private String actorName(Long userId) {
        UserAccountMapper mapper = userAccountMapperProvider == null ? null : userAccountMapperProvider.getIfAvailable();
        UserAccount account = mapper == null ? null : mapper.selectById(userId);
        return account == null ? "用户-" + userId : account.getName();
    }

    /**
     * 获取跟进任务 Mapper，任务列表必须真实读取跟进任务表。
     */
    private FollowTaskMapper requireFollowTaskMapper() {
        FollowTaskMapper mapper = followTaskMapperProvider == null ? null : followTaskMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("跟进任务组件不可用");
        }
        return mapper;
    }

    /**
     * 创建当前租户的查询工厂，CRM 读取入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 读取可选文本参数，空字符串视为未传值。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 读取整数参数，兼容 JSON 数字和字符串数字，错误时返回清晰业务提示。
     */
    private int intValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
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
