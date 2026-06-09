package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CrmActivityMapper;
import com.aicode.saas.module.crm.mapper.CrmActivityRelationMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.CrmActivity;
import com.aicode.saas.module.crm.model.CrmActivityRelation;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 租户统一活动服务，负责站内活动列表、对象时间线和手动活动写入的租户隔离与数据范围收敛。
 */
@Service
public class TenantActivityService {
    private final ObjectProvider<CrmActivityMapper> activityMapperProvider;
    private final ObjectProvider<CrmActivityRelationMapper> relationMapperProvider;
    private final CrmDataScopeResolver dataScopeResolver;
    private ObjectProvider<TenantDataScopeService> tenantDataScopeServiceProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;

    /**
     * 注入统一活动所需 Mapper 和数据范围解析器，租户编号始终来自登录态上下文。
     */
    @Autowired
    public TenantActivityService(ObjectProvider<CrmActivityMapper> activityMapperProvider,
                                 ObjectProvider<CrmActivityRelationMapper> relationMapperProvider,
                                 CrmDataScopeResolver dataScopeResolver,
                                 ObjectProvider<CustomerMapper> customerMapperProvider,
                                 ObjectProvider<LeadMapper> leadMapperProvider,
                                 ObjectProvider<OpportunityMapper> opportunityMapperProvider) {
        this.activityMapperProvider = activityMapperProvider;
        this.relationMapperProvider = relationMapperProvider;
        this.dataScopeResolver = dataScopeResolver;
        this.customerMapperProvider = customerMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
    }

    /**
     * 注入通用对象数据范围服务，协作客户或协作商机的对象时间线读取复用该服务判定。
     */
    @Autowired
    public void setTenantDataScopeServiceProvider(ObjectProvider<TenantDataScopeService> tenantDataScopeServiceProvider) {
        this.tenantDataScopeServiceProvider = tenantDataScopeServiceProvider;
    }

    /**
     * 查询当前租户活动列表，支持今日、逾期、本周、负责人、对象、状态和活动类型筛选。
     */
    public List<Map<String, Object>> tenantActivities(Long tenantId, Long currentUserId, String roleCode,
                                                      Map<String, Object> filters) {
        Long requestedOwnerUserId = optionalLong(param(filters, "ownerUserId"));
        List<Long> ownerUserIds = readableOwnerUserIds(tenantId, currentUserId, roleCode, requestedOwnerUserId);
        String objectType = normalizeOptionalObjectType(optionalString(param(filters, "objectType")));
        Long objectId = optionalLong(param(filters, "objectId"));
        List<Long> relationActivityIds = relationActivityIdsForFilter(tenantId, currentUserId, roleCode,
                objectType, objectId);
        QueryWrapper<CrmActivity> query = activityQuery(tenantId, ownerUserIds, filters, relationActivityIds);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (CrmActivity activity : safeList(requireActivityMapper().selectList(query))) {
            if (!matchesActivityFilters(activity, tenantId, ownerUserIds, filters, relationActivityIds)) {
                continue;
            }
            rows.add(activityRow(activity));
        }
        return rows;
    }

    /**
     * 查询销售工作台今日行动队列，将待处理活动按逾期、今日和未来七天分组。
     */
    public Map<String, Object> tenantActionQueue(Long tenantId, Long currentUserId, String roleCode,
                                                 LocalDateTime now) {
        LocalDateTime current = now == null ? LocalDateTime.now() : now;
        LocalDateTime todayStart = current.toLocalDate().atStartOfDay();
        LocalDateTime tomorrowStart = todayStart.plusDays(1);
        LocalDateTime futureEnd = todayStart.plusDays(8);
        List<Map<String, Object>> pendingActivities = tenantActivities(tenantId, currentUserId, roleCode,
                row("scope", "pending"));
        List<Map<String, Object>> overdueActions = new ArrayList<>();
        List<Map<String, Object>> todayActions = new ArrayList<>();
        List<Map<String, Object>> futureActions = new ArrayList<>();
        for (Map<String, Object> activity : pendingActivities) {
            LocalDateTime dueAt = asDateTime(activity.get("dueAt"));
            if (dueAt == null) {
                continue;
            }
            if (dueAt.isBefore(todayStart)) {
                overdueActions.add(actionRow(activity, dueAt, true));
            } else if (dueAt.isBefore(tomorrowStart)) {
                todayActions.add(actionRow(activity, dueAt, false));
            } else if (dueAt.isBefore(futureEnd)) {
                futureActions.add(actionRow(activity, dueAt, false));
            }
        }
        return row(
                "todayActions", limitRows(todayActions, 8),
                "overdueActions", limitRows(overdueActions, 8),
                "futureActions", limitRows(futureActions, 8),
                "totalPendingCount", overdueActions.size() + todayActions.size() + futureActions.size()
        );
    }

    /**
     * 查询站内活动日历事件，日期区间来自前端但租户和负责人范围始终由登录态收敛。
     */
    public List<Map<String, Object>> tenantActivityCalendar(Long tenantId, Long currentUserId, String roleCode,
                                                            Map<String, Object> filters) {
        Long requestedOwnerUserId = optionalLong(param(filters, "ownerUserId"));
        List<Long> ownerUserIds = readableOwnerUserIds(tenantId, currentUserId, roleCode, requestedOwnerUserId);
        LocalDate startDate = optionalDate(param(filters, "startDate"), LocalDate.now());
        LocalDate endDate = optionalDate(param(filters, "endDate"), startDate.plusDays(7));
        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("日历结束日期不能早于开始日期");
        }
        LocalDateTime startAt = startDate.atStartOfDay();
        LocalDateTime endExclusive = endDate.plusDays(1).atStartOfDay();
        QueryWrapper<CrmActivity> query = ownerScopedQuery(new QueryWrapper<CrmActivity>()
                .eq("tenant_id", tenantId), ownerUserIds)
                .and(wrapper -> wrapper.ge("due_at", startAt).lt("due_at", endExclusive)
                        .or()
                        .ge("occurred_at", startAt).lt("occurred_at", endExclusive))
                .orderByAsc("due_at")
                .orderByAsc("occurred_at")
                .orderByDesc("created_at");
        List<Map<String, Object>> events = new ArrayList<>();
        for (CrmActivity activity : safeList(requireActivityMapper().selectList(query))) {
            if (!matchesCalendarWindow(activity, tenantId, ownerUserIds, startAt, endExclusive)) {
                continue;
            }
            events.add(calendarEventRow(activity, activityTime(activity)));
        }
        return events;
    }

    /**
     * 创建手动站内活动，忽略前端提交的租户编号并按角色范围确定可信负责人。
     */
    public Map<String, Object> createManualActivity(Long tenantId, Long actorUserId, String roleCode,
                                                    Map<String, Object> body) {
        Long ownerUserId = writableOwnerUserId(tenantId, actorUserId, roleCode, body);
        String title = stringValue(param(body, "title"), "活动标题不能为空");
        String objectType = normalizeOptionalObjectType(optionalString(param(body, "objectType")));
        Long objectId = optionalLong(param(body, "objectId"));
        if (objectType != null && objectId != null) {
            ensureReadableObject(tenantId, actorUserId, roleCode, objectType, objectId);
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime dueAt = optionalLocalDateTime(param(body, "dueAt"), "活动截止时间格式无效");
        LocalDateTime occurredAt = optionalLocalDateTime(param(body, "occurredAt"), "活动发生时间格式无效");
        CrmActivity activity = new CrmActivity(null, tenantId, "manual_note",
                optionalString(param(body, "channel")), title, optionalString(param(body, "content")),
                optionalString(param(body, "nextAction")),
                objectType == null ? "manual" : objectType,
                objectId == null ? actorUserId : objectId,
                "customer".equals(objectType) ? objectId : null,
                "lead".equals(objectType) ? objectId : null,
                "opportunity".equals(objectType) ? objectId : null,
                ownerUserId, actorUserId, occurredAt, dueAt,
                normalizeActivityStatus(optionalString(param(body, "activityStatus")), "pending"),
                normalizePriority(optionalString(param(body, "priority"))),
                "manual_note", null,
                "manual_note:" + tenantId + ":" + actorUserId + ":" + now,
                actorUserId, actorUserId);
        requireActivityMapper().insert(activity);
        if (objectType != null && objectId != null) {
            requireRelationMapper().insert(new CrmActivityRelation(null, tenantId, activity.getId(),
                    objectType, objectId, "primary"));
        }
        return activityRow(activity);
    }

    /**
     * 查询对象时间线活动，必须先校验对象可读，再读取活动关联表并做租户二次过滤。
     */
    public List<Map<String, Object>> tenantObjectActivities(Long tenantId, Long currentUserId, String roleCode,
                                                           String objectType, Long objectId) {
        String normalizedType = normalizeRequiredObjectType(objectType);
        if (objectId == null) {
            throw new IllegalArgumentException("对象编号不能为空");
        }
        ensureReadableObject(tenantId, currentUserId, roleCode, normalizedType, objectId);
        List<Long> activityIds = relationActivityIds(tenantId, normalizedType, objectId);
        if (activityIds.isEmpty()) {
            return new ArrayList<>();
        }
        Set<Long> allowedActivityIds = new HashSet<>(activityIds);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (CrmActivity activity : safeList(requireActivityMapper().selectList(new QueryWrapper<CrmActivity>()
                .eq("tenant_id", tenantId)
                .in("id", activityIds)
                .orderByDesc("occurred_at")
                .orderByAsc("due_at")
                .orderByDesc("created_at")))) {
            if (activity == null || !tenantId.equals(activity.getTenantId())
                    || !allowedActivityIds.contains(activity.getId())) {
                continue;
            }
            rows.add(activityRow(activity));
        }
        return rows;
    }

    /**
     * 构造活动列表查询条件，查询层先收敛租户、负责人、状态、时间和对象活动 ID。
     */
    private QueryWrapper<CrmActivity> activityQuery(Long tenantId, List<Long> ownerUserIds,
                                                   Map<String, Object> filters, List<Long> relationActivityIds) {
        QueryWrapper<CrmActivity> query = ownerScopedQuery(new QueryWrapper<CrmActivity>()
                .eq("tenant_id", tenantId), ownerUserIds);
        if (relationActivityIds != null) {
            if (relationActivityIds.isEmpty()) {
                query.apply("1 = 0");
            } else {
                query.in("id", relationActivityIds);
            }
        }
        String activityType = optionalString(param(filters, "activityType"));
        if (activityType != null) {
            query.eq("activity_type", activityType);
        }
        applyScopeFilter(query, normalizeActivityScope(filters));
        return query.orderByAsc("due_at").orderByDesc("occurred_at").orderByDesc("created_at");
    }

    /**
     * 根据活动范围追加状态和截止时间条件，今日与逾期都只统计待处理活动。
     */
    private void applyScopeFilter(QueryWrapper<CrmActivity> query, String scope) {
        LocalDate today = LocalDate.now();
        if ("today".equals(scope)) {
            query.eq("activity_status", "pending").lt("due_at", today.plusDays(1).atStartOfDay());
            return;
        }
        if ("overdue".equals(scope)) {
            query.eq("activity_status", "pending").lt("due_at", today.atStartOfDay());
            return;
        }
        if ("week".equals(scope)) {
            query.eq("activity_status", "pending").lt("due_at", today.plusDays(7).atStartOfDay());
            return;
        }
        query.eq("activity_status", scope);
    }

    /**
     * 对 Mapper 返回结果再做租户、负责人、活动范围、类型和对象 ID 过滤，防御测试桩或异常 SQL 返回越界行。
     */
    private boolean matchesActivityFilters(CrmActivity activity, Long tenantId, List<Long> ownerUserIds,
                                           Map<String, Object> filters, List<Long> relationActivityIds) {
        if (activity == null || !tenantId.equals(activity.getTenantId())) {
            return false;
        }
        if (!canReadOwner(ownerUserIds, activity.getOwnerUserId())) {
            return false;
        }
        if (relationActivityIds != null && !relationActivityIds.contains(activity.getId())) {
            return false;
        }
        String activityType = optionalString(param(filters, "activityType"));
        if (activityType != null && !activityType.equals(activity.getActivityType())) {
            return false;
        }
        return matchesScope(activity, normalizeActivityScope(filters));
    }

    /**
     * 在内存层复核活动范围，避免异常 Mapper 返回未满足状态或截止时间条件的数据。
     */
    private boolean matchesScope(CrmActivity activity, String scope) {
        LocalDate today = LocalDate.now();
        if ("today".equals(scope)) {
            return "pending".equals(activity.getActivityStatus())
                    && activity.getDueAt() != null
                    && activity.getDueAt().isBefore(today.plusDays(1).atStartOfDay());
        }
        if ("overdue".equals(scope)) {
            return "pending".equals(activity.getActivityStatus())
                    && activity.getDueAt() != null
                    && activity.getDueAt().isBefore(today.atStartOfDay());
        }
        if ("week".equals(scope)) {
            return "pending".equals(activity.getActivityStatus())
                    && activity.getDueAt() != null
                    && activity.getDueAt().isBefore(today.plusDays(7).atStartOfDay());
        }
        return scope.equals(activity.getActivityStatus());
    }

    /**
     * 二次校验日历活动的租户、负责人和时间窗口，防御异常 Mapper 返回越界行。
     */
    private boolean matchesCalendarWindow(CrmActivity activity, Long tenantId, List<Long> ownerUserIds,
                                          LocalDateTime startAt, LocalDateTime endExclusive) {
        if (activity == null || !tenantId.equals(activity.getTenantId())
                || !canReadOwner(ownerUserIds, activity.getOwnerUserId())) {
            return false;
        }
        LocalDateTime time = activityTime(activity);
        return time != null && !time.isBefore(startAt) && time.isBefore(endExclusive);
    }

    /**
     * 构造工作台行动项行，保留原活动字段并补充前端分组展示所需短标签。
     */
    private Map<String, Object> actionRow(Map<String, Object> activity, LocalDateTime actionAt, boolean overdue) {
        Map<String, Object> row = new LinkedHashMap<>(activity);
        row.put("actionAt", actionAt);
        row.put("overdue", overdue);
        row.put("activityTypeName", activityTypeName(optionalString(activity.get("activityType"))));
        row.put("objectTypeName", objectTypeName(optionalString(activity.get("primaryObjectType"))));
        return row;
    }

    /**
     * 构造日历事件行，日历只展示站内活动，不对接外部日历或真实消息触达。
     */
    private Map<String, Object> calendarEventRow(CrmActivity activity, LocalDateTime startAt) {
        return row(
                "id", activity.getId(),
                "title", activity.getTitle(),
                "activityType", activity.getActivityType(),
                "activityTypeName", activityTypeName(activity.getActivityType()),
                "activityStatus", activity.getActivityStatus(),
                "status", activity.getActivityStatus(),
                "startAt", startAt,
                "dueAt", activity.getDueAt(),
                "occurredAt", activity.getOccurredAt(),
                "primaryObjectType", activity.getPrimaryObjectType(),
                "primaryObjectTypeName", objectTypeName(activity.getPrimaryObjectType()),
                "primaryObjectId", activity.getPrimaryObjectId(),
                "ownerUserId", activity.getOwnerUserId(),
                "sourceObjectType", activity.getSourceObjectType(),
                "sourceObjectId", activity.getSourceObjectId()
        );
    }

    /**
     * 计算活动在日历上的展示时间，待办优先使用截止时间，已发生事实回落发生时间。
     */
    private LocalDateTime activityTime(CrmActivity activity) {
        if (activity == null) {
            return null;
        }
        if (activity.getDueAt() != null) {
            return activity.getDueAt();
        }
        return activity.getOccurredAt();
    }

    /**
     * 限制工作台每组行动项数量，避免首屏被长列表挤占。
     */
    private List<Map<String, Object>> limitRows(List<Map<String, Object>> rows, int limit) {
        List<Map<String, Object>> limited = new ArrayList<>();
        if (rows == null || limit <= 0) {
            return limited;
        }
        for (Map<String, Object> row : rows) {
            if (limited.size() >= limit) {
                break;
            }
            limited.add(row);
        }
        return limited;
    }

    /**
     * 将活动类型映射为工作台短文案，便于前端保持紧凑列表。
     */
    private String activityTypeName(String activityType) {
        if ("communication".equals(activityType)) {
            return "客户沟通";
        }
        if ("lead_follow".equals(activityType)) {
            return "线索跟进";
        }
        if ("follow_task".equals(activityType)) {
            return "跟进任务";
        }
        if ("meeting".equals(activityType)) {
            return "会议";
        }
        if ("revisit".equals(activityType)) {
            return "回访";
        }
        if ("quote_confirmation".equals(activityType)) {
            return "报价确认";
        }
        if ("renewal_reminder".equals(activityType)) {
            return "续约提醒";
        }
        if ("opportunity_action".equals(activityType)) {
            return "商机动作";
        }
        if ("visit_plan".equals(activityType)) {
            return "拜访计划";
        }
        if ("visit_checkin".equals(activityType)) {
            return "拜访签到";
        }
        if ("visit_result".equals(activityType)) {
            return "拜访结果";
        }
        return "站内活动";
    }

    /**
     * 将主对象类型映射为前端可读文案。
     */
    private String objectTypeName(String objectType) {
        if ("customer".equals(objectType)) {
            return "客户";
        }
        if ("lead".equals(objectType)) {
            return "线索";
        }
        if ("opportunity".equals(objectType)) {
            return "商机";
        }
        if ("visit_plan".equals(objectType)) {
            return "拜访";
        }
        return "活动";
    }

    /**
     * 解析活动列表范围，支持 scope、activityStatus 和 status 三种入参名称。
     */
    private String normalizeActivityScope(Map<String, Object> filters) {
        String scope = optionalString(param(filters, "scope"));
        if (scope == null) {
            scope = optionalString(param(filters, "activityStatus"));
        }
        if (scope == null) {
            scope = optionalString(param(filters, "status"));
        }
        if (scope == null) {
            return "today";
        }
        scope = scope.toLowerCase(Locale.ROOT);
        if ("today".equals(scope) || "overdue".equals(scope) || "week".equals(scope)
                || "pending".equals(scope) || "completed".equals(scope)
                || "closed".equals(scope) || "cancelled".equals(scope)) {
            return scope;
        }
        throw new IllegalArgumentException("活动范围只能是 today、overdue、week、pending、completed、closed 或 cancelled");
    }

    /**
     * 根据筛选对象读取活动 ID，并在读取前复用对象读权限守卫。
     */
    private List<Long> relationActivityIdsForFilter(Long tenantId, Long currentUserId, String roleCode,
                                                    String objectType, Long objectId) {
        if (objectType == null && objectId == null) {
            return null;
        }
        if (objectType == null || objectId == null) {
            throw new IllegalArgumentException("活动对象筛选必须同时提供对象类型和对象编号");
        }
        ensureReadableObject(tenantId, currentUserId, roleCode, objectType, objectId);
        return relationActivityIds(tenantId, objectType, objectId);
    }

    /**
     * 从活动关联表读取对象关联活动 ID，异常跨租户或跨对象返回会被二次过滤。
     */
    private List<Long> relationActivityIds(Long tenantId, String objectType, Long objectId) {
        List<Long> activityIds = new ArrayList<>();
        for (CrmActivityRelation relation : safeList(requireRelationMapper().selectList(new QueryWrapper<CrmActivityRelation>()
                .eq("tenant_id", tenantId)
                .eq("object_type", objectType)
                .eq("object_id", objectId)
                .orderByDesc("activity_id")))) {
            if (relation == null || !tenantId.equals(relation.getTenantId())
                    || !objectType.equals(relation.getObjectType()) || !objectId.equals(relation.getObjectId())
                    || relation.getActivityId() == null) {
                continue;
            }
            activityIds.add(relation.getActivityId());
        }
        return activityIds;
    }

    /**
     * 校验客户、线索或商机对象在当前租户和角色数据范围内可读。
     */
    private void ensureReadableObject(Long tenantId, Long currentUserId, String roleCode,
                                      String objectType, Long objectId) {
        List<Long> ownerUserIds = readableOwnerUserIds(tenantId, currentUserId, roleCode, null);
        if ("customer".equals(objectType)) {
            TenantDataScopeService objectScopeService = optionalTenantDataScopeService();
            QueryWrapper<Customer> query = new QueryWrapper<Customer>()
                    .eq("tenant_id", tenantId).eq("id", objectId);
            if (objectScopeService == null) {
                ownerScopedQuery(query, ownerUserIds);
            }
            Customer customer = requireCustomerMapper().selectOne(query);
            if (customer == null || !tenantId.equals(customer.getTenantId())
                    || !canReadObject(objectScopeService, tenantId, currentUserId, roleCode,
                    objectType, objectId, customer.getOwnerUserId(), ownerUserIds)) {
                throw new IllegalArgumentException("客户不存在或无权读取");
            }
            return;
        }
        if ("lead".equals(objectType)) {
            Lead lead = requireLeadMapper().selectOne(ownerScopedQuery(new QueryWrapper<Lead>()
                    .eq("tenant_id", tenantId).eq("id", objectId), ownerUserIds));
            if (lead == null || !tenantId.equals(lead.getTenantId())
                    || !canReadOwner(ownerUserIds, lead.getOwnerUserId())) {
                throw new IllegalArgumentException("线索不存在或无权读取");
            }
            return;
        }
        if ("opportunity".equals(objectType)) {
            TenantDataScopeService objectScopeService = optionalTenantDataScopeService();
            QueryWrapper<Opportunity> query = new QueryWrapper<Opportunity>()
                    .eq("tenant_id", tenantId).eq("id", objectId);
            if (objectScopeService == null) {
                ownerScopedQuery(query, ownerUserIds);
            }
            Opportunity opportunity = requireOpportunityMapper().selectOne(query);
            if (opportunity == null || !tenantId.equals(opportunity.getTenantId())
                    || !canReadObject(objectScopeService, tenantId, currentUserId, roleCode,
                    objectType, objectId, opportunity.getOwnerUserId(), ownerUserIds)) {
                throw new IllegalArgumentException("商机不存在或无权读取");
            }
            return;
        }
        throw new IllegalArgumentException("活动对象类型只能是 customer、lead 或 opportunity");
    }

    /**
     * 计算手动活动写入负责人，普通成员强制使用本人，管理角色必须落在服务端可读范围内。
     */
    private Long writableOwnerUserId(Long tenantId, Long actorUserId, String roleCode, Map<String, Object> body) {
        Long requestedOwnerUserId = optionalLong(param(body, "ownerUserId"));
        Long ownerCandidate = canRequestOwner(roleCode)
                ? (requestedOwnerUserId == null ? actorUserId : requestedOwnerUserId)
                : actorUserId;
        List<Long> ownerUserIds = readableOwnerUserIds(tenantId, actorUserId, roleCode, ownerCandidate);
        if (ownerUserIds != null && !ownerUserIds.contains(ownerCandidate)) {
            throw new IllegalArgumentException("活动负责人不在当前角色数据范围内");
        }
        return ownerCandidate;
    }

    /**
     * 判断角色是否允许在写入手动活动时指定团队负责人。
     */
    private boolean canRequestOwner(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode)
                || "tenant_admin".equals(roleCode) || "department_manager".equals(roleCode);
    }

    /**
     * 读取服务端可信负责人范围，数据范围解析器缺失时按本人范围兜底。
     */
    private List<Long> readableOwnerUserIds(Long tenantId, Long currentUserId, String roleCode,
                                            Long requestedOwnerUserId) {
        if (dataScopeResolver != null) {
            return dataScopeResolver.readableOwnerUserIds(tenantId, currentUserId, roleCode, requestedOwnerUserId);
        }
        if (canRequestOwner(roleCode)) {
            return requestedOwnerUserId == null ? null : singleton(requestedOwnerUserId);
        }
        return singleton(currentUserId);
    }

    /**
     * 给含 owner_user_id 的查询追加负责人范围，空集合用 1=0 表达不可读任何数据。
     */
    private <T> QueryWrapper<T> ownerScopedQuery(QueryWrapper<T> query, List<Long> ownerUserIds) {
        if (ownerUserIds == null) {
            return query;
        }
        if (ownerUserIds.isEmpty()) {
            return query.apply("1 = 0");
        }
        if (ownerUserIds.size() == 1) {
            return query.eq("owner_user_id", ownerUserIds.get(0));
        }
        return query.in("owner_user_id", ownerUserIds);
    }

    /**
     * 判断实体负责人是否落在当前可读集合内，null 集合表示租户全量可读。
     */
    private boolean canReadOwner(List<Long> ownerUserIds, Long ownerUserId) {
        if (ownerUserIds == null) {
            return true;
        }
        return ownerUserId != null && ownerUserIds.contains(ownerUserId);
    }

    /**
     * 判断对象是否可读；客户和商机可通过显式协作关系补充可见性，线索仍只按负责人范围。
     */
    private boolean canReadObject(TenantDataScopeService objectScopeService, Long tenantId, Long currentUserId,
                                  String roleCode, String objectType, Long objectId, Long ownerUserId,
                                  List<Long> ownerUserIds) {
        if (objectScopeService != null && ("customer".equals(objectType) || "opportunity".equals(objectType))) {
            return objectScopeService.canReadObject(tenantId, currentUserId, roleCode,
                    objectType, objectId, ownerUserId);
        }
        return canReadOwner(ownerUserIds, ownerUserId);
    }

    /**
     * 获取可选对象数据范围服务，未装配时保持原负责人范围兜底。
     */
    private TenantDataScopeService optionalTenantDataScopeService() {
        return tenantDataScopeServiceProvider == null ? null : tenantDataScopeServiceProvider.getIfAvailable();
    }

    /**
     * 将活动实体转换为接口返回行，保持活动主字段和兼容 status 字段同时输出。
     */
    private Map<String, Object> activityRow(CrmActivity activity) {
        return row(
                "id", activity.getId(),
                "tenantId", activity.getTenantId(),
                "activityType", activity.getActivityType(),
                "channel", activity.getChannel(),
                "title", activity.getTitle(),
                "content", activity.getContent(),
                "nextAction", activity.getNextAction(),
                "primaryObjectType", activity.getPrimaryObjectType(),
                "primaryObjectId", activity.getPrimaryObjectId(),
                "customerId", activity.getCustomerId(),
                "leadId", activity.getLeadId(),
                "opportunityId", activity.getOpportunityId(),
                "ownerUserId", activity.getOwnerUserId(),
                "actorUserId", activity.getActorUserId(),
                "occurredAt", activity.getOccurredAt(),
                "dueAt", activity.getDueAt(),
                "activityStatus", activity.getActivityStatus(),
                "status", activity.getActivityStatus(),
                "priority", activity.getPriority(),
                "sourceObjectType", activity.getSourceObjectType(),
                "sourceObjectId", activity.getSourceObjectId(),
                "sourceEventKey", activity.getSourceEventKey(),
                "createdByUserId", activity.getCreatedByUserId(),
                "updatedByUserId", activity.getUpdatedByUserId(),
                "createdAt", activity.getCreatedAt(),
                "updatedAt", activity.getUpdatedAt()
        );
    }

    /**
     * 规范化可选对象类型，空值表示不按对象过滤。
     */
    private String normalizeOptionalObjectType(String objectType) {
        if (objectType == null) {
            return null;
        }
        return normalizeRequiredObjectType(objectType);
    }

    /**
     * 规范化必填对象类型，当前活动写入和对象时间线只接入客户、线索和商机。
     */
    private String normalizeRequiredObjectType(String objectType) {
        String normalized = optionalString(objectType);
        if (normalized == null) {
            throw new IllegalArgumentException("活动对象类型不能为空");
        }
        normalized = normalized.toLowerCase(Locale.ROOT);
        if ("customer".equals(normalized) || "lead".equals(normalized) || "opportunity".equals(normalized)) {
            return normalized;
        }
        throw new IllegalArgumentException("活动对象类型只能是 customer、lead 或 opportunity");
    }

    /**
     * 规范化手动活动状态，未传值时使用待处理状态。
     */
    private String normalizeActivityStatus(String status, String defaultStatus) {
        if (status == null) {
            return defaultStatus;
        }
        status = status.toLowerCase(Locale.ROOT);
        if ("pending".equals(status) || "completed".equals(status)
                || "closed".equals(status) || "cancelled".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("活动状态只能是 pending、completed、closed 或 cancelled");
    }

    /**
     * 规范化活动优先级，空值统一回落普通优先级。
     */
    private String normalizePriority(String priority) {
        if (priority == null) {
            return "normal";
        }
        priority = priority.toLowerCase(Locale.ROOT);
        if ("normal".equals(priority) || "medium".equals(priority)
                || "high".equals(priority) || "urgent".equals(priority)) {
            return priority;
        }
        throw new IllegalArgumentException("活动优先级只能是 normal、medium、high 或 urgent");
    }

    /**
     * 获取活动 Mapper，活动查询和写入必须真实访问统一活动表。
     */
    private CrmActivityMapper requireActivityMapper() {
        CrmActivityMapper mapper = activityMapperProvider == null ? null : activityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("统一活动组件不可用");
        }
        return mapper;
    }

    /**
     * 获取活动关联 Mapper，对象时间线必须通过关联表聚合活动。
     */
    private CrmActivityRelationMapper requireRelationMapper() {
        CrmActivityRelationMapper mapper = relationMapperProvider == null ? null : relationMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("活动关联组件不可用");
        }
        return mapper;
    }

    /**
     * 获取客户 Mapper，对象活动读取前必须校验客户可读。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    /**
     * 获取线索 Mapper，对象活动读取前必须校验线索可读。
     */
    private LeadMapper requireLeadMapper() {
        LeadMapper mapper = leadMapperProvider == null ? null : leadMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("线索组件不可用");
        }
        return mapper;
    }

    /**
     * 获取商机 Mapper，对象活动读取前必须校验商机可读。
     */
    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机组件不可用");
        }
        return mapper;
    }

    /**
     * 读取必填文本参数并做空白清洗。
     */
    private String stringValue(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 读取可选文本参数，空白值视为未传。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 读取可选 Long 参数，兼容 JSON 数字和字符串数字。
     */
    private Long optionalLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        return Long.valueOf(String.valueOf(value).trim());
    }

    /**
     * 读取可选日期时间参数，支持 yyyy-MM-dd 和 ISO LocalDateTime。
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
     * 读取可选日期，日历筛选只接受 yyyy-MM-dd。
     */
    private LocalDate optionalDate(Object value, LocalDate defaultValue) {
        String text = optionalString(value);
        if (text == null) {
            return defaultValue;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("日历日期格式必须是 yyyy-MM-dd");
        }
    }

    /**
     * 将活动行中的时间字段还原为 LocalDateTime，兼容测试和 JSON 风格字符串。
     */
    private LocalDateTime asDateTime(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDateTime) {
            return (LocalDateTime) value;
        }
        return LocalDateTime.parse(String.valueOf(value));
    }

    /**
     * 安全读取请求参数 Map，空请求体按未传参数处理。
     */
    private Object param(Map<String, Object> params, String key) {
        return params == null ? null : params.get(key);
    }

    /**
     * 将可能为空的列表转换为空集合，避免调用方重复判空。
     */
    private <T> List<T> safeList(List<T> rows) {
        return rows == null ? new ArrayList<T>() : rows;
    }

    /**
     * 构造单值负责人集合，空用户编号返回空集合表示不可读。
     */
    private List<Long> singleton(Long value) {
        List<Long> values = new ArrayList<>();
        if (value != null) {
            values.add(value);
        }
        return values;
    }

    /**
     * 按顺序构造返回行，保证测试和前端消费字段稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
