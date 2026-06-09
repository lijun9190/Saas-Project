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
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 租户活动模板服务，负责把预置站内模板生成统一活动，并用活动幂等键保护重复任务周期。
 */
@Service
public class TenantActivityTemplateService {
    private static final int DEFAULT_REPEAT_OCCURRENCES = 3;
    private static final int MAX_REPEAT_OCCURRENCES = 31;
    private static final DateTimeFormatter COMPACT_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final ObjectProvider<CrmActivityMapper> activityMapperProvider;
    private final ObjectProvider<CrmActivityRelationMapper> relationMapperProvider;
    private final CrmDataScopeResolver dataScopeResolver;
    private ObjectProvider<TenantDataScopeService> tenantDataScopeServiceProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;

    /**
     * 注入活动模板生成所需 Mapper 和数据范围解析器，租户与负责人范围始终以登录态为准。
     */
    @Autowired
    public TenantActivityTemplateService(ObjectProvider<CrmActivityMapper> activityMapperProvider,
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
     * 注入通用对象数据范围服务，让协作客户和协作商机也能按受控权限创建站内模板活动。
     */
    @Autowired
    public void setTenantDataScopeServiceProvider(ObjectProvider<TenantDataScopeService> tenantDataScopeServiceProvider) {
        this.tenantDataScopeServiceProvider = tenantDataScopeServiceProvider;
    }

    /**
     * 返回系统预置的站内活动模板，模板只描述 CRM 内部待办，不承诺真实电话、消息或外部日历同步。
     */
    public List<Map<String, Object>> activityTemplates() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ActivityTemplate template : templates()) {
            rows.add(templateRow(template));
        }
        return rows;
    }

    /**
     * 按模板创建一次性站内活动，活动租户、操作者、负责人和关联对象都在服务端重新校验。
     */
    public Map<String, Object> createActivityFromTemplate(Long tenantId, Long actorUserId, String roleCode,
                                                          String templateCode, Map<String, Object> body) {
        ActivityTemplate template = requireTemplate(templateCode);
        TemplateActivityRequest request = parseTemplateActivityRequest(tenantId, actorUserId, roleCode,
                template, body, false);
        String sourceEventKey = "activity_template:" + template.code + ":once:"
                + tenantId + ":" + actorUserId + ":" + LocalDateTime.now().format(COMPACT_TIME_FORMATTER)
                + ":" + Math.abs(System.nanoTime());
        CrmActivity activity = buildActivity(tenantId, actorUserId, template, request,
                "activity_template", null, sourceEventKey);
        insertActivityWithRelation(activity, request.objectType, request.objectId);
        return activityRow(activity, template.code, null, false);
    }

    /**
     * 预览重复任务计划，返回每个周期是否已有同幂等键活动，不写入数据库。
     */
    public Map<String, Object> previewRecurringActivities(Long tenantId, Long actorUserId, String roleCode,
                                                          String templateCode, Map<String, Object> body) {
        ActivityTemplate template = requireTemplate(templateCode);
        TemplateActivityRequest request = parseTemplateActivityRequest(tenantId, actorUserId, roleCode,
                template, body, true);
        List<RepeatOccurrence> occurrences = repeatOccurrences(body);
        List<Map<String, Object>> items = new ArrayList<>();
        int existingCount = 0;
        for (RepeatOccurrence occurrence : occurrences) {
            String sourceEventKey = repeatSourceEventKey(template.code, request, occurrence);
            CrmActivity existing = existingActivity(tenantId, sourceEventKey);
            boolean exists = existing != null && tenantId.equals(existing.getTenantId());
            if (exists) {
                existingCount++;
            }
            items.add(repeatRow(template, request, occurrence, sourceEventKey, exists, false,
                    existing == null ? null : existing.getId()));
        }
        return row("templateCode", template.code,
                "repeatType", repeatType(body),
                "items", items,
                "existingCount", existingCount,
                "createdCount", 0,
                "skippedCount", existingCount);
    }

    /**
     * 正式生成重复站内活动，同一租户、模板、对象、负责人和周期已存在时直接跳过。
     */
    public Map<String, Object> generateRecurringActivities(Long tenantId, Long actorUserId, String roleCode,
                                                           String templateCode, Map<String, Object> body) {
        ActivityTemplate template = requireTemplate(templateCode);
        TemplateActivityRequest request = parseTemplateActivityRequest(tenantId, actorUserId, roleCode,
                template, body, true);
        List<RepeatOccurrence> occurrences = repeatOccurrences(body);
        List<Map<String, Object>> items = new ArrayList<>();
        int createdCount = 0;
        int skippedCount = 0;
        for (RepeatOccurrence occurrence : occurrences) {
            String sourceEventKey = repeatSourceEventKey(template.code, request, occurrence);
            CrmActivity existing = existingActivity(tenantId, sourceEventKey);
            if (existing != null && tenantId.equals(existing.getTenantId())) {
                skippedCount++;
                items.add(repeatRow(template, request, occurrence, sourceEventKey, true, false, existing.getId()));
                continue;
            }
            TemplateActivityRequest occurrenceRequest = request.withDueAt(occurrence.dueAt);
            CrmActivity activity = buildActivity(tenantId, actorUserId, template, occurrenceRequest,
                    "activity_template_repeat", null, sourceEventKey);
            try {
                insertActivityWithRelation(activity, request.objectType, request.objectId);
                createdCount++;
                items.add(repeatRow(template, request, occurrence, sourceEventKey, false, true, activity.getId()));
            } catch (DuplicateKeyException ex) {
                // 唯一键是重复任务最后防线，并发生成时把冲突视为已存在周期，避免向上暴露数据库异常。
                CrmActivity duplicated = existingActivity(tenantId, sourceEventKey);
                skippedCount++;
                items.add(repeatRow(template, request, occurrence, sourceEventKey, true, false,
                        duplicated == null ? null : duplicated.getId()));
            }
        }
        return row("templateCode", template.code,
                "repeatType", repeatType(body),
                "items", items,
                "createdCount", createdCount,
                "skippedCount", skippedCount);
    }

    /**
     * 解析模板活动请求，先确定负责人范围，再校验关联对象，防止为不可读对象生成待办。
     */
    private TemplateActivityRequest parseTemplateActivityRequest(Long tenantId, Long actorUserId, String roleCode,
                                                                 ActivityTemplate template,
                                                                 Map<String, Object> body,
                                                                 boolean repeat) {
        Long ownerUserId = writableOwnerUserId(tenantId, actorUserId, roleCode, body);
        String objectType = normalizeRequiredObjectType(optionalString(param(body, "objectType")));
        Long objectId = requiredLong(param(body, "objectId"), "活动对象编号不能为空");
        ensureTemplateAllowsObject(template, objectType);
        ObjectRef objectRef = ensureReadableObject(tenantId, actorUserId, roleCode, ownerUserId, objectType, objectId);
        LocalDateTime dueAt = repeat ? null : optionalLocalDateTime(param(body, "dueAt"),
                defaultDueAt(), "活动截止时间格式无效");
        return new TemplateActivityRequest(ownerUserId, objectType, objectId,
                objectRef.customerId, objectRef.leadId, objectRef.opportunityId,
                limitedText(firstText(param(body, "title"), template.title), 128),
                limitedText(firstText(param(body, "content"), template.content), 1000),
                limitedText(firstText(param(body, "nextAction"), template.nextAction), 1000),
                normalizePriority(optionalString(param(body, "priority")), template.priority),
                dueAt);
    }

    /**
     * 创建统一活动实体，模板活动始终是站内 pending 待办。
     */
    private CrmActivity buildActivity(Long tenantId, Long actorUserId, ActivityTemplate template,
                                      TemplateActivityRequest request, String sourceObjectType,
                                      Long sourceObjectId, String sourceEventKey) {
        return new CrmActivity(null, tenantId, template.activityType, "station",
                request.title, request.content, request.nextAction,
                request.objectType, request.objectId,
                request.customerId, request.leadId, request.opportunityId,
                request.ownerUserId, actorUserId, null, request.dueAt,
                "pending", request.priority, sourceObjectType, sourceObjectId,
                sourceEventKey, actorUserId, actorUserId);
    }

    /**
     * 插入活动并写入主对象关联，活动 ID 必须由数据库或测试桩回填。
     */
    private void insertActivityWithRelation(CrmActivity activity, String objectType, Long objectId) {
        requireActivityMapper().insert(activity);
        if (activity.getId() == null) {
            throw new IllegalStateException("活动编号不能为空");
        }
        requireRelationMapper().insert(new CrmActivityRelation(null, activity.getTenantId(), activity.getId(),
                objectType, objectId, "primary"));
    }

    /**
     * 查询同来源幂等键的活动，重复任务以该键作为周期保护边界。
     */
    private CrmActivity existingActivity(Long tenantId, String sourceEventKey) {
        return requireActivityMapper().selectOne(new QueryWrapper<CrmActivity>()
                .eq("tenant_id", tenantId)
                .eq("source_event_key", sourceEventKey));
    }

    /**
     * 解析重复计划中的每个发生周期，最多生成 31 个周期，避免误操作批量写入过大。
     */
    private List<RepeatOccurrence> repeatOccurrences(Map<String, Object> body) {
        String repeatType = repeatType(body);
        LocalDate startDate = requiredDate(param(body, "startDate"), "重复开始日期不能为空");
        LocalDate endDate = optionalDate(param(body, "endDate"), null, "重复结束日期格式必须是 yyyy-MM-dd");
        int occurrences = optionalInt(param(body, "occurrences"), endDate == null ? DEFAULT_REPEAT_OCCURRENCES : MAX_REPEAT_OCCURRENCES);
        if (occurrences < 1 || occurrences > MAX_REPEAT_OCCURRENCES) {
            throw new IllegalArgumentException("重复次数必须在 1 到 31 之间");
        }
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("重复结束日期不能早于开始日期");
        }
        LocalTime dueTime = optionalTime(param(body, "dueTime"), LocalTime.of(9, 0));
        List<RepeatOccurrence> rows = new ArrayList<>();
        LocalDate cursor = startDate;
        while (rows.size() < occurrences && (endDate == null || !cursor.isAfter(endDate))) {
            String periodKey = periodKey(repeatType, cursor);
            rows.add(new RepeatOccurrence(cursor, cursor.atTime(dueTime), periodKey));
            cursor = nextDate(cursor, repeatType);
        }
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("重复计划至少需要生成一个周期");
        }
        return rows;
    }

    /**
     * 生成重复任务幂等键，同一周期内再次生成会命中相同来源键。
     */
    private String repeatSourceEventKey(String templateCode, TemplateActivityRequest request,
                                        RepeatOccurrence occurrence) {
        return "activity_template_repeat:" + templateCode + ":" + request.objectType + ":"
                + request.objectId + ":" + request.ownerUserId + ":"
                + occurrence.periodKey;
    }

    /**
     * 根据重复类型推进下一次日期。
     */
    private LocalDate nextDate(LocalDate date, String repeatType) {
        if ("daily".equals(repeatType)) {
            return date.plusDays(1);
        }
        if ("weekly".equals(repeatType)) {
            return date.plusWeeks(1);
        }
        return date.plusMonths(1);
    }

    /**
     * 计算周期键，周重复按 ISO 周聚合，月重复按自然月聚合。
     */
    private String periodKey(String repeatType, LocalDate date) {
        if ("daily".equals(repeatType)) {
            return "daily:" + date;
        }
        if ("weekly".equals(repeatType)) {
            WeekFields weekFields = WeekFields.ISO;
            int year = date.get(weekFields.weekBasedYear());
            int week = date.get(weekFields.weekOfWeekBasedYear());
            return "weekly:" + year + "-W" + (week < 10 ? "0" + week : String.valueOf(week));
        }
        return "monthly:" + date.getYear() + "-" + twoDigits(date.getMonthValue());
    }

    /**
     * 规范化重复类型，当前 P0 只支持每日、每周和每月。
     */
    private String repeatType(Map<String, Object> body) {
        String value = optionalString(param(body, "repeatType"));
        if (value == null) {
            return "weekly";
        }
        value = value.toLowerCase(Locale.ROOT);
        if ("daily".equals(value) || "weekly".equals(value) || "monthly".equals(value)) {
            return value;
        }
        throw new IllegalArgumentException("重复类型只能是 daily、weekly 或 monthly");
    }

    /**
     * 校验模板允许绑定的对象类型，避免报价确认等模板挂到无关对象。
     */
    private void ensureTemplateAllowsObject(ActivityTemplate template, String objectType) {
        if (!template.allowedObjectTypes.contains(objectType)) {
            throw new IllegalArgumentException("该活动模板不支持当前对象类型");
        }
    }

    /**
     * 校验客户、线索或商机在当前租户和目标负责人范围内可读。
     */
    private ObjectRef ensureReadableObject(Long tenantId, Long actorUserId, String roleCode,
                                           Long ownerUserId, String objectType, Long objectId) {
        List<Long> ownerUserIds = readableOwnerUserIds(tenantId, actorUserId, roleCode, ownerUserId);
        if ("customer".equals(objectType)) {
            TenantDataScopeService objectScopeService = optionalTenantDataScopeService();
            QueryWrapper<Customer> query = new QueryWrapper<Customer>()
                    .eq("tenant_id", tenantId).eq("id", objectId);
            if (objectScopeService == null) {
                ownerScopedQuery(query, ownerUserIds);
            }
            Customer customer = requireCustomerMapper().selectOne(query);
            if (customer == null || !tenantId.equals(customer.getTenantId())
                    || !canReadObject(objectScopeService, tenantId, actorUserId, roleCode,
                    objectType, objectId, customer.getOwnerUserId(), ownerUserIds)) {
                throw new IllegalArgumentException("客户不存在或无权读取");
            }
            return new ObjectRef(objectId, null, null);
        }
        if ("lead".equals(objectType)) {
            Lead lead = requireLeadMapper().selectOne(ownerScopedQuery(new QueryWrapper<Lead>()
                    .eq("tenant_id", tenantId).eq("id", objectId), ownerUserIds));
            if (lead == null || !tenantId.equals(lead.getTenantId())
                    || !canReadOwner(ownerUserIds, lead.getOwnerUserId())) {
                throw new IllegalArgumentException("线索不存在或无权读取");
            }
            return new ObjectRef(null, objectId, null);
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
                    || !canReadObject(objectScopeService, tenantId, actorUserId, roleCode,
                    objectType, objectId, opportunity.getOwnerUserId(), ownerUserIds)) {
                throw new IllegalArgumentException("商机不存在或无权读取");
            }
            return new ObjectRef(opportunity.getCustomerId(), null, objectId);
        }
        throw new IllegalArgumentException("活动对象类型只能是 customer、lead 或 opportunity");
    }

    /**
     * 计算可信负责人，普通成员只能给自己生成模板活动。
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
     * 判断当前角色是否可以为团队成员创建模板活动。
     */
    private boolean canRequestOwner(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode)
                || "tenant_admin".equals(roleCode) || "department_manager".equals(roleCode);
    }

    /**
     * 读取服务端可信负责人范围，缺少数据范围解析器时按安全兜底策略计算。
     */
    private List<Long> readableOwnerUserIds(Long tenantId, Long actorUserId, String roleCode,
                                            Long requestedOwnerUserId) {
        if (dataScopeResolver != null) {
            return dataScopeResolver.readableOwnerUserIds(tenantId, actorUserId, roleCode, requestedOwnerUserId);
        }
        if (canRequestOwner(roleCode)) {
            return requestedOwnerUserId == null ? null : singleton(requestedOwnerUserId);
        }
        return singleton(actorUserId);
    }

    /**
     * 给含 owner_user_id 的对象查询追加负责人范围。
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
     * 判断对象负责人是否仍在服务端可读范围内。
     */
    private boolean canReadOwner(List<Long> ownerUserIds, Long ownerUserId) {
        return ownerUserIds == null || (ownerUserId != null && ownerUserIds.contains(ownerUserId));
    }

    /**
     * 判断模板活动关联对象是否可读；客户和商机允许显式协作关系补充，线索仍按负责人范围。
     */
    private boolean canReadObject(TenantDataScopeService objectScopeService, Long tenantId, Long actorUserId,
                                  String roleCode, String objectType, Long objectId, Long objectOwnerUserId,
                                  List<Long> ownerUserIds) {
        if (objectScopeService != null && ("customer".equals(objectType) || "opportunity".equals(objectType))) {
            return objectScopeService.canReadObject(tenantId, actorUserId, roleCode,
                    objectType, objectId, objectOwnerUserId);
        }
        return canReadOwner(ownerUserIds, objectOwnerUserId);
    }

    /**
     * 获取可选对象数据范围服务，缺失时维持负责人范围安全兜底。
     */
    private TenantDataScopeService optionalTenantDataScopeService() {
        return tenantDataScopeServiceProvider == null ? null : tenantDataScopeServiceProvider.getIfAvailable();
    }

    /**
     * 将模板实体转换为前端展示行。
     */
    private Map<String, Object> templateRow(ActivityTemplate template) {
        return row("code", template.code,
                "name", template.name,
                "activityType", template.activityType,
                "templateTitle", template.title,
                "defaultContent", template.content,
                "defaultNextAction", template.nextAction,
                "priority", template.priority,
                "allowedObjectTypes", template.allowedObjectTypes,
                "repeatSupported", true,
                "description", template.description);
    }

    /**
     * 将活动实体转换为接口返回行，并补充模板编码。
     */
    private Map<String, Object> activityRow(CrmActivity activity, String templateCode,
                                            String periodKey, boolean duplicated) {
        return row("id", activity.getId(),
                "tenantId", activity.getTenantId(),
                "templateCode", templateCode,
                "activityType", activity.getActivityType(),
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
                "dueAt", activity.getDueAt(),
                "activityStatus", activity.getActivityStatus(),
                "status", activity.getActivityStatus(),
                "priority", activity.getPriority(),
                "sourceObjectType", activity.getSourceObjectType(),
                "sourceEventKey", activity.getSourceEventKey(),
                "repeatPeriodKey", periodKey,
                "duplicated", duplicated);
    }

    /**
     * 构造重复计划返回行，前端可用 generated 和 duplicated 区分写入结果。
     */
    private Map<String, Object> repeatRow(ActivityTemplate template, TemplateActivityRequest request,
                                          RepeatOccurrence occurrence, String sourceEventKey,
                                          boolean duplicated, boolean generated, Long activityId) {
        return row("id", activityId,
                "templateCode", template.code,
                "title", request.title,
                "primaryObjectType", request.objectType,
                "primaryObjectId", request.objectId,
                "ownerUserId", request.ownerUserId,
                "dueAt", occurrence.dueAt,
                "repeatDate", occurrence.date,
                "repeatPeriodKey", occurrence.periodKey,
                "sourceEventKey", sourceEventKey,
                "duplicated", duplicated,
                "generated", generated);
    }

    /**
     * 读取模板配置，不允许前端提交任意模板编码绕过白名单。
     */
    private ActivityTemplate requireTemplate(String templateCode) {
        String normalizedCode = optionalString(templateCode);
        for (ActivityTemplate template : templates()) {
            if (template.code.equals(normalizedCode)) {
                return template;
            }
        }
        throw new IllegalArgumentException("活动模板不存在");
    }

    /**
     * 预置 P0 常用销售活动模板。
     */
    private List<ActivityTemplate> templates() {
        List<String> allObjects = Arrays.asList("customer", "lead", "opportunity");
        List<String> customerAndOpportunity = Arrays.asList("customer", "opportunity");
        return Arrays.asList(
                new ActivityTemplate("common_follow_up", "常用跟进", "follow_task",
                        "跟进客户需求", "确认客户当前需求、预算和下一步安排。",
                        "补充沟通记录并更新下一次站内待办。", "normal", allObjects,
                        "适用于日常线索、客户和商机跟进。"),
                new ActivityTemplate("meeting", "会议", "meeting",
                        "安排客户会议", "记录会议目标、参与人和待确认事项。",
                        "会后沉淀会议纪要和下一步动作。", "medium", allObjects,
                        "用于站内会议安排和后续行动记录。"),
                new ActivityTemplate("revisit", "回访", "revisit",
                        "客户回访", "确认产品使用、服务满意度和潜在新需求。",
                        "更新客户健康状态或补充后续跟进。", "normal", allObjects,
                        "用于客户或线索回访提醒。"),
                new ActivityTemplate("quote_confirmation", "报价确认", "quote_confirmation",
                        "确认报价反馈", "确认报价有效期、采购流程和关键决策人反馈。",
                        "根据反馈更新商机阶段或补充报价说明。", "high", customerAndOpportunity,
                        "用于报价后的站内确认提醒。"),
                new ActivityTemplate("renewal_reminder", "续约提醒", "renewal_reminder",
                        "续约风险跟进", "确认续约窗口、使用价值和续约阻塞点。",
                        "必要时创建续约商机或更新合同续约备注。", "high", customerAndOpportunity,
                        "用于合同到期前的站内续约提醒。")
        );
    }

    /**
     * 获取活动 Mapper，模板生成必须真实写入统一活动表。
     */
    private CrmActivityMapper requireActivityMapper() {
        CrmActivityMapper mapper = activityMapperProvider == null ? null : activityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("统一活动组件不可用");
        }
        return mapper;
    }

    /**
     * 获取活动关联 Mapper，模板活动需要进入对象时间线。
     */
    private CrmActivityRelationMapper requireRelationMapper() {
        CrmActivityRelationMapper mapper = relationMapperProvider == null ? null : relationMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("活动关联组件不可用");
        }
        return mapper;
    }

    /**
     * 获取客户 Mapper，用于模板活动对象读权限校验。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    /**
     * 获取线索 Mapper，用于模板活动对象读权限校验。
     */
    private LeadMapper requireLeadMapper() {
        LeadMapper mapper = leadMapperProvider == null ? null : leadMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("线索组件不可用");
        }
        return mapper;
    }

    /**
     * 获取商机 Mapper，用于模板活动对象读权限校验。
     */
    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机组件不可用");
        }
        return mapper;
    }

    /**
     * 规范化必填对象类型，模板活动当前只支持客户、线索和商机。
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
     * 规范化活动优先级，空值回落模板默认优先级。
     */
    private String normalizePriority(String priority, String defaultPriority) {
        String value = priority == null ? defaultPriority : priority.toLowerCase(Locale.ROOT);
        if ("normal".equals(value) || "medium".equals(value)
                || "high".equals(value) || "urgent".equals(value)) {
            return value;
        }
        throw new IllegalArgumentException("活动优先级只能是 normal、medium、high 或 urgent");
    }

    /**
     * 读取可选日期时间，支持 yyyy-MM-dd 和 ISO LocalDateTime。
     */
    private LocalDateTime optionalLocalDateTime(Object value, LocalDateTime defaultValue, String message) {
        String text = optionalString(value);
        if (text == null) {
            return defaultValue;
        }
        try {
            if (text.length() == 10) {
                return LocalDate.parse(text).atTime(9, 0);
            }
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取必填日期。
     */
    private LocalDate requiredDate(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return optionalDate(text, null, "日期格式必须是 yyyy-MM-dd");
    }

    /**
     * 读取可选日期。
     */
    private LocalDate optionalDate(Object value, LocalDate defaultValue, String message) {
        String text = optionalString(value);
        if (text == null) {
            return defaultValue;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取可选时间，重复任务只接受 HH:mm。
     */
    private LocalTime optionalTime(Object value, LocalTime defaultValue) {
        String text = optionalString(value);
        if (text == null) {
            return defaultValue;
        }
        try {
            return LocalTime.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("重复任务时间格式必须是 HH:mm");
        }
    }

    /**
     * 读取必填 Long 参数。
     */
    private Long requiredLong(Object value, String message) {
        Long parsed = optionalLong(value);
        if (parsed == null) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    /**
     * 读取可选 Long 参数。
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
     * 读取可选整数参数。
     */
    private int optionalInt(Object value, int defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        return Integer.valueOf(String.valueOf(value).trim());
    }

    /**
     * 读取可选文本，空白统一视为未传。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 返回第一个非空文本。
     */
    private String firstText(Object first, Object fallback) {
        String text = optionalString(first);
        return text == null ? optionalString(fallback) : text;
    }

    /**
     * 限制模板标题和正文长度，避免超过活动字段容量。
     */
    private String limitedText(String value, int maxLength) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        return text.length() > maxLength ? text.substring(0, maxLength) : text;
    }

    /**
     * 默认一次性模板活动安排在次日 9 点，避免没有截止时间的待办丢出行动队列。
     */
    private LocalDateTime defaultDueAt() {
        return LocalDate.now().plusDays(1).atTime(9, 0);
    }

    /**
     * 读取请求参数 Map。
     */
    private Object param(Map<String, Object> params, String key) {
        return params == null ? null : params.get(key);
    }

    /**
     * 构造单负责人集合。
     */
    private List<Long> singleton(Long value) {
        List<Long> rows = new ArrayList<>();
        if (value != null) {
            rows.add(value);
        }
        return rows;
    }

    /**
     * 两位数字格式化，保证周期键稳定。
     */
    private String twoDigits(int value) {
        return value < 10 ? "0" + value : String.valueOf(value);
    }

    /**
     * 按顺序构造返回行，保持接口字段稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 活动模板定义，集中保存预置模板的业务文案和可绑定对象类型。
     */
    private static class ActivityTemplate {
        private final String code;
        private final String name;
        private final String activityType;
        private final String title;
        private final String content;
        private final String nextAction;
        private final String priority;
        private final List<String> allowedObjectTypes;
        private final String description;

        /**
         * 创建活动模板定义。
         */
        private ActivityTemplate(String code, String name, String activityType, String title,
                                 String content, String nextAction, String priority,
                                 List<String> allowedObjectTypes, String description) {
            this.code = code;
            this.name = name;
            this.activityType = activityType;
            this.title = title;
            this.content = content;
            this.nextAction = nextAction;
            this.priority = priority;
            this.allowedObjectTypes = allowedObjectTypes;
            this.description = description;
        }
    }

    /**
     * 模板活动请求，保存通过服务端校验后的可信负责人、对象和活动文案。
     */
    private static class TemplateActivityRequest {
        private final Long ownerUserId;
        private final String objectType;
        private final Long objectId;
        private final Long customerId;
        private final Long leadId;
        private final Long opportunityId;
        private final String title;
        private final String content;
        private final String nextAction;
        private final String priority;
        private final LocalDateTime dueAt;

        /**
         * 创建模板活动请求快照。
         */
        private TemplateActivityRequest(Long ownerUserId, String objectType, Long objectId,
                                        Long customerId, Long leadId, Long opportunityId,
                                        String title, String content, String nextAction,
                                        String priority, LocalDateTime dueAt) {
            this.ownerUserId = ownerUserId;
            this.objectType = objectType;
            this.objectId = objectId;
            this.customerId = customerId;
            this.leadId = leadId;
            this.opportunityId = opportunityId;
            this.title = title;
            this.content = content;
            this.nextAction = nextAction;
            this.priority = priority;
            this.dueAt = dueAt;
        }

        /**
         * 为重复周期生成带具体截止时间的新请求，其他可信字段保持不变。
         */
        private TemplateActivityRequest withDueAt(LocalDateTime dueAt) {
            return new TemplateActivityRequest(ownerUserId, objectType, objectId,
                    customerId, leadId, opportunityId, title, content, nextAction, priority, dueAt);
        }
    }

    /**
     * 重复任务发生周期，保存日期、截止时间和幂等周期键。
     */
    private static class RepeatOccurrence {
        private final LocalDate date;
        private final LocalDateTime dueAt;
        private final String periodKey;

        /**
         * 创建重复周期。
         */
        private RepeatOccurrence(LocalDate date, LocalDateTime dueAt, String periodKey) {
            this.date = date;
            this.dueAt = dueAt;
            this.periodKey = periodKey;
        }
    }

    /**
     * 已校验对象的冗余活动字段。
     */
    private static class ObjectRef {
        private final Long customerId;
        private final Long leadId;
        private final Long opportunityId;

        /**
         * 创建对象冗余字段快照。
         */
        private ObjectRef(Long customerId, Long leadId, Long opportunityId) {
            this.customerId = customerId;
            this.leadId = leadId;
            this.opportunityId = opportunityId;
        }
    }
}
