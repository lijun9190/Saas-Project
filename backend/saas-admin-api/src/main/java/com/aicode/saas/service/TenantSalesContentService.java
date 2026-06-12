package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.PlaybookChecklistMapper;
import com.aicode.saas.module.crm.mapper.PlaybookExecutionMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.mapper.SalesContentMapper;
import com.aicode.saas.module.crm.mapper.SalesContentUsageMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.PlaybookChecklist;
import com.aicode.saas.module.crm.model.PlaybookExecution;
import com.aicode.saas.module.crm.model.Quote;
import com.aicode.saas.module.crm.model.SalesContent;
import com.aicode.saas.module.crm.model.SalesContentUsage;
import com.aicode.saas.module.crm.model.Ticket;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 租户销售内容服务，统一承接内容维护、上下文推荐、Playbook 执行和效果统计。
 */
@Service
public class TenantSalesContentService {
    private static final List<String> CONTENT_TYPES =
            Arrays.asList("talk", "quote", "renewal", "ticket");
    private static final List<String> SCENE_TYPES =
            Arrays.asList("stage", "quote", "renewal", "ticket");
    private static final List<String> OBJECT_TYPES =
            Arrays.asList("lead", "customer", "opportunity", "quote", "contract", "renewal", "ticket");
    private static final List<String> USAGE_ACTIONS =
            Arrays.asList("view", "copy", "apply", "complete", "skip", "result");
    private static final Pattern SENSITIVE_TEXT = Pattern.compile(
            "(?i)(bearer\\s+[a-z0-9._-]+|sk-[a-z0-9_-]+|api[_-]?key\\s*[:=]|token\\s*[:=]|"
                    + "password\\s*[:=]|storageKey|jdbc:[a-z]+:|[a-z]:\\\\)");

    private final ObjectProvider<SalesContentMapper> contentMapperProvider;
    private final ObjectProvider<PlaybookChecklistMapper> checklistMapperProvider;
    private final ObjectProvider<PlaybookExecutionMapper> executionMapperProvider;
    private final ObjectProvider<SalesContentUsageMapper> usageMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<QuoteMapper> quoteMapperProvider;
    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<TicketMapper> ticketMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final CrmDataScopeResolver dataScopeResolver;
    private final TenantDataScopeService tenantDataScopeService;

    /**
     * 注入内容库、CRM 对象、审计和数据范围依赖。
     */
    public TenantSalesContentService(ObjectProvider<SalesContentMapper> contentMapperProvider,
                                     ObjectProvider<PlaybookChecklistMapper> checklistMapperProvider,
                                     ObjectProvider<PlaybookExecutionMapper> executionMapperProvider,
                                     ObjectProvider<SalesContentUsageMapper> usageMapperProvider,
                                     ObjectProvider<LeadMapper> leadMapperProvider,
                                     ObjectProvider<CustomerMapper> customerMapperProvider,
                                     ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                     ObjectProvider<QuoteMapper> quoteMapperProvider,
                                     ObjectProvider<ContractMapper> contractMapperProvider,
                                     ObjectProvider<TicketMapper> ticketMapperProvider,
                                     ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                     CrmDataScopeResolver dataScopeResolver,
                                     TenantDataScopeService tenantDataScopeService) {
        this.contentMapperProvider = contentMapperProvider;
        this.checklistMapperProvider = checklistMapperProvider;
        this.executionMapperProvider = executionMapperProvider;
        this.usageMapperProvider = usageMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.quoteMapperProvider = quoteMapperProvider;
        this.contractMapperProvider = contractMapperProvider;
        this.ticketMapperProvider = ticketMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.dataScopeResolver = dataScopeResolver;
        this.tenantDataScopeService = tenantDataScopeService;
    }

    /**
     * 查询当前租户内容，管理列表可包含停用项，业务推荐只返回启用项。
     */
    public List<Map<String, Object>> contents(Long tenantId, String contentType, Boolean enabled) {
        QueryWrapper<SalesContent> query = new QueryWrapper<SalesContent>()
                .eq("tenant_id", tenantId)
                .orderByAsc("sort_order")
                .orderByDesc("updated_at");
        if (contentType != null && !contentType.trim().isEmpty()) {
            query.eq("content_type", normalizeContentType(contentType));
        }
        if (enabled != null) {
            query.eq("enabled", enabled);
        }
        List<SalesContent> rows = requireContentMapper().selectList(query);
        List<Map<String, Object>> result = new ArrayList<>();
        if (rows != null) {
            for (SalesContent content : rows) {
                if (content != null && tenantId.equals(content.getTenantId())) {
                    result.add(contentRow(content, null));
                }
            }
        }
        return result;
    }

    /**
     * 新增或更新内容，内容编码在租户内唯一且请求体不能改变租户边界。
     */
    public Map<String, Object> saveContent(Long tenantId, Long actorUserId, Map<String, Object> body) {
        Long id = optionalLong(param(body, "id"));
        SalesContent existing = id == null ? null : requireContentMapper().selectOne(
                new QueryWrapper<SalesContent>().eq("tenant_id", tenantId).eq("id", id));
        String contentCode = existing == null
                ? requiredCode(param(body, "contentCode"), "内容编码不能为空")
                : existing.getContentCode();
        String contentType = normalizeContentType(requiredString(param(body, "contentType"), "内容类型不能为空"));
        String title = limitedText(param(body, "title"), 128, "标题不能为空");
        String contentBody = safeBusinessText(param(body, "contentBody"), 5000, "内容正文不能为空");
        String industries = normalizedCsv(param(body, "applicableIndustries"));
        String stages = normalizedCsv(param(body, "applicableStages"));
        String customerTypes = normalizedCsv(param(body, "applicableCustomerTypes"));
        String roles = normalizedCsv(param(body, "visibleRoles"));
        int sortOrder = boundedInt(param(body, "sortOrder"), 0, 0, 9999, "内容排序必须在 0 到 9999 之间");
        if (existing == null) {
            SalesContent duplicated = requireContentMapper().selectOne(new QueryWrapper<SalesContent>()
                    .eq("tenant_id", tenantId).eq("content_code", contentCode));
            if (duplicated != null) {
                throw new IllegalArgumentException("内容编码已存在");
            }
            existing = new SalesContent(null, tenantId, contentCode, contentType, title, contentBody,
                    industries, stages, customerTypes, roles, sortOrder, actorUserId);
            requireContentMapper().insert(existing);
            writeAudit(tenantId, actorUserId, "sales_content.created", "创建销售内容 " + contentCode,
                    "sales_content", existing.getId());
        } else {
            existing.update(contentType, title, contentBody, industries, stages, customerTypes, roles,
                    sortOrder, actorUserId);
            requireContentMapper().updateById(existing);
            writeAudit(tenantId, actorUserId, "sales_content.updated", "更新销售内容 " + contentCode,
                    "sales_content", existing.getId());
        }
        return contentRow(existing, null);
    }

    /**
     * 启用或停用内容，停用内容不会继续进入对象推荐。
     */
    public Map<String, Object> changeContentStatus(Long tenantId, Long actorUserId, Long contentId,
                                                   boolean enabled) {
        SalesContent content = requireContent(tenantId, contentId);
        content.changeEnabled(enabled, actorUserId);
        requireContentMapper().updateById(content);
        writeAudit(tenantId, actorUserId, "sales_content.status_changed",
                "销售内容 " + content.getContentCode() + " 启用状态变更为 " + enabled,
                "sales_content", contentId);
        return contentRow(content, null);
    }

    /**
     * 查询当前租户检查项定义，管理页面可按场景筛选。
     */
    public List<Map<String, Object>> checklists(Long tenantId, String sceneType, Boolean enabled) {
        QueryWrapper<PlaybookChecklist> query = new QueryWrapper<PlaybookChecklist>()
                .eq("tenant_id", tenantId)
                .orderByAsc("sort_order")
                .orderByDesc("updated_at");
        if (sceneType != null && !sceneType.trim().isEmpty()) {
            query.eq("scene_type", normalizeSceneType(sceneType));
        }
        if (enabled != null) {
            query.eq("enabled", enabled);
        }
        List<PlaybookChecklist> rows = requireChecklistMapper().selectList(query);
        List<Map<String, Object>> result = new ArrayList<>();
        if (rows != null) {
            for (PlaybookChecklist checklist : rows) {
                if (checklist != null && tenantId.equals(checklist.getTenantId())) {
                    result.add(checklistRow(checklist, null));
                }
            }
        }
        return result;
    }

    /**
     * 新增或更新 Playbook 检查项，适用阶段和角色均保存为受控逗号列表。
     */
    public Map<String, Object> saveChecklist(Long tenantId, Long actorUserId, Map<String, Object> body) {
        Long id = optionalLong(param(body, "id"));
        PlaybookChecklist existing = id == null ? null : requireChecklistMapper().selectOne(
                new QueryWrapper<PlaybookChecklist>().eq("tenant_id", tenantId).eq("id", id));
        String checklistCode = existing == null
                ? requiredCode(param(body, "checklistCode"), "检查项编码不能为空")
                : existing.getChecklistCode();
        String sceneType = normalizeSceneType(requiredString(param(body, "sceneType"), "场景不能为空"));
        String title = limitedText(param(body, "title"), 128, "检查项标题不能为空");
        String description = optionalSafeText(param(body, "description"), 1000);
        String stages = normalizedCsv(param(body, "applicableStages"));
        String roles = normalizedCsv(param(body, "applicableRoles"));
        boolean required = booleanValue(param(body, "requiredFlag"), false);
        String defaultOwnerRole = optionalCode(param(body, "defaultOwnerRole"));
        int dueDays = boundedInt(param(body, "dueDays"), 0, 0, 365, "截止天数必须在 0 到 365 之间");
        int sortOrder = boundedInt(param(body, "sortOrder"), 0, 0, 9999, "检查项排序必须在 0 到 9999 之间");
        if (existing == null) {
            PlaybookChecklist duplicated = requireChecklistMapper().selectOne(new QueryWrapper<PlaybookChecklist>()
                    .eq("tenant_id", tenantId).eq("checklist_code", checklistCode));
            if (duplicated != null) {
                throw new IllegalArgumentException("检查项编码已存在");
            }
            existing = new PlaybookChecklist(null, tenantId, checklistCode, sceneType, title, description,
                    stages, roles, required, defaultOwnerRole, dueDays, sortOrder, actorUserId);
            requireChecklistMapper().insert(existing);
            writeAudit(tenantId, actorUserId, "playbook_checklist.created",
                    "创建检查项 " + checklistCode, "playbook_checklist", existing.getId());
        } else {
            existing.update(sceneType, title, description, stages, roles, required, defaultOwnerRole,
                    dueDays, sortOrder, actorUserId);
            requireChecklistMapper().updateById(existing);
            writeAudit(tenantId, actorUserId, "playbook_checklist.updated",
                    "更新检查项 " + checklistCode, "playbook_checklist", existing.getId());
        }
        return checklistRow(existing, null);
    }

    /**
     * 启用或停用检查项，停用后不再为新对象物化执行记录。
     */
    public Map<String, Object> changeChecklistStatus(Long tenantId, Long actorUserId, Long checklistId,
                                                     boolean enabled) {
        PlaybookChecklist checklist = requireChecklist(tenantId, checklistId);
        checklist.changeEnabled(enabled, actorUserId);
        requireChecklistMapper().updateById(checklist);
        writeAudit(tenantId, actorUserId, "playbook_checklist.status_changed",
                "检查项 " + checklist.getChecklistCode() + " 启用状态变更为 " + enabled,
                "playbook_checklist", checklistId);
        return checklistRow(checklist, null);
    }

    /**
     * 按对象行业、阶段、客户类型和当前角色推荐启用内容。
     */
    public List<Map<String, Object>> recommendations(Long tenantId, Long actorUserId, String roleCode,
                                                     String objectType, Long objectId, String contentType) {
        ObjectContext context = requireObjectContext(tenantId, actorUserId, roleCode, objectType, objectId);
        List<SalesContent> rows = requireContentMapper().selectList(new QueryWrapper<SalesContent>()
                .eq("tenant_id", tenantId)
                .eq("enabled", true)
                .orderByAsc("sort_order")
                .orderByDesc("updated_at"));
        List<Map<String, Object>> result = new ArrayList<>();
        if (rows == null) {
            return result;
        }
        for (SalesContent content : rows) {
            if (content == null || !tenantId.equals(content.getTenantId())) {
                continue;
            }
            if (contentType != null && !contentType.trim().isEmpty()
                    && !normalizeContentType(contentType).equals(content.getContentType())) {
                continue;
            }
            String reason = recommendationReason(content, context, roleCode);
            if (reason != null) {
                result.add(contentRow(content, reason));
            }
        }
        return result;
    }

    /**
     * 为对象物化匹配的检查项，重复调用会复用已有执行记录。
     */
    @Transactional(rollbackFor = Exception.class)
    public List<Map<String, Object>> materializePlaybook(Long tenantId, Long actorUserId, String roleCode,
                                                        String objectType, Long objectId, String sceneType) {
        ObjectContext context = requireObjectContext(tenantId, actorUserId, roleCode, objectType, objectId);
        String normalizedScene = normalizeSceneType(sceneType);
        List<PlaybookChecklist> definitions = requireChecklistMapper().selectList(
                new QueryWrapper<PlaybookChecklist>()
                        .eq("tenant_id", tenantId)
                        .eq("scene_type", normalizedScene)
                        .eq("enabled", true)
                        .orderByAsc("sort_order"));
        List<Map<String, Object>> result = new ArrayList<>();
        if (definitions == null) {
            return result;
        }
        for (PlaybookChecklist checklist : definitions) {
            if (!matchesCsv(checklist.getApplicableStages(), context.stage)
                    || !matchesCsv(checklist.getApplicableRoles(), roleCode)) {
                continue;
            }
            PlaybookExecution execution = requireExecutionMapper().selectOne(
                    new QueryWrapper<PlaybookExecution>()
                            .eq("tenant_id", tenantId)
                            .eq("checklist_id", checklist.getId())
                            .eq("object_type", normalizeObjectType(objectType))
                            .eq("object_id", objectId));
            if (execution == null) {
                String reason = playbookRecommendationReason(checklist, context, roleCode);
                execution = new PlaybookExecution(null, tenantId, checklist.getId(),
                        normalizeObjectType(objectType), objectId, actorUserId,
                        dueAt(checklist.getDueDays()), reason);
                try {
                    requireExecutionMapper().insert(execution);
                } catch (DuplicateKeyException ex) {
                    execution = requireExecutionMapper().selectOne(new QueryWrapper<PlaybookExecution>()
                            .eq("tenant_id", tenantId)
                            .eq("checklist_id", checklist.getId())
                            .eq("object_type", normalizeObjectType(objectType))
                            .eq("object_id", objectId));
                }
            }
            result.add(executionRow(checklist, execution));
        }
        return result;
    }

    /**
     * 查询对象已有 Playbook 执行状态，不自动创建新记录。
     */
    public List<Map<String, Object>> playbookExecutions(Long tenantId, Long actorUserId, String roleCode,
                                                        String objectType, Long objectId) {
        requireObjectContext(tenantId, actorUserId, roleCode, objectType, objectId);
        List<PlaybookExecution> executions = requireExecutionMapper().selectList(
                new QueryWrapper<PlaybookExecution>()
                        .eq("tenant_id", tenantId)
                        .eq("object_type", normalizeObjectType(objectType))
                        .eq("object_id", objectId)
                        .orderByAsc("due_at"));
        List<Map<String, Object>> result = new ArrayList<>();
        if (executions == null) {
            return result;
        }
        for (PlaybookExecution execution : executions) {
            PlaybookChecklist checklist = requireChecklistMapper().selectOne(
                    new QueryWrapper<PlaybookChecklist>()
                            .eq("tenant_id", tenantId)
                            .eq("id", execution.getChecklistId()));
            if (checklist != null) {
                result.add(executionRow(checklist, execution));
            }
        }
        return result;
    }

    /**
     * 完成或跳过对象检查项，必填检查项跳过时必须提供原因。
     */
    public Map<String, Object> updateExecution(Long tenantId, Long actorUserId, String roleCode,
                                               Long executionId, String status, String skipReason) {
        PlaybookExecution execution = requireExecutionMapper().selectOne(
                new QueryWrapper<PlaybookExecution>().eq("tenant_id", tenantId).eq("id", executionId));
        if (execution == null) {
            throw new IllegalArgumentException("Playbook 执行记录不存在");
        }
        requireObjectContext(tenantId, actorUserId, roleCode, execution.getObjectType(), execution.getObjectId());
        PlaybookChecklist checklist = requireChecklist(tenantId, execution.getChecklistId());
        String normalizedStatus = requiredString(status, "执行状态不能为空").toLowerCase(Locale.ROOT);
        if ("completed".equals(normalizedStatus)) {
            execution.complete(actorUserId);
            recordUsageInternal(tenantId, actorUserId, roleCode, null, checklist.getId(),
                    execution.getObjectType(), execution.getObjectId(), "complete", null);
        } else if ("skipped".equals(normalizedStatus)) {
            String reason = limitedText(skipReason, 500, "跳过原因不能为空");
            execution.skip(actorUserId, reason);
            recordUsageInternal(tenantId, actorUserId, roleCode, null, checklist.getId(),
                    execution.getObjectType(), execution.getObjectId(), "skip", reason);
        } else {
            throw new IllegalArgumentException("执行状态只能是 completed 或 skipped");
        }
        requireExecutionMapper().updateById(execution);
        writeAudit(tenantId, actorUserId, "playbook_execution.updated",
                "检查项 " + checklist.getChecklistCode() + " 状态更新为 " + normalizedStatus,
                execution.getObjectType(), execution.getObjectId());
        return executionRow(checklist, execution);
    }

    /**
     * 记录内容查看、复制或应用，正文不写入使用记录。
     */
    public Map<String, Object> recordContentUsage(Long tenantId, Long actorUserId, String roleCode,
                                                  Long contentId, String objectType, Long objectId,
                                                  String actionType) {
        requireObjectContext(tenantId, actorUserId, roleCode, objectType, objectId);
        SalesContent content = requireContent(tenantId, contentId);
        if (!Boolean.TRUE.equals(content.getEnabled()) || !matchesCsv(content.getVisibleRoles(), roleCode)) {
            throw new IllegalArgumentException("内容已停用或当前角色不可见");
        }
        String action = normalizeUsageAction(actionType);
        if (!Arrays.asList("view", "copy", "apply").contains(action)) {
            throw new IllegalArgumentException("内容使用动作无效");
        }
        SalesContentUsage usage = recordUsageInternal(tenantId, actorUserId, roleCode, contentId, null,
                normalizeObjectType(objectType), objectId, action, null);
        if ("apply".equals(action)) {
            writeAudit(tenantId, actorUserId, "sales_content.applied",
                    "应用销售内容 " + content.getContentCode(), normalizeObjectType(objectType), objectId);
        }
        return usageRow(usage);
    }

    /**
     * 记录对象结果，用于汇总内容使用后的赢单、通过、续约或关闭结果。
     */
    public Map<String, Object> recordObjectResult(Long tenantId, Long actorUserId, String roleCode,
                                                  String objectType, Long objectId, String objectResult) {
        requireObjectContext(tenantId, actorUserId, roleCode, objectType, objectId);
        String result = requiredCode(objectResult, "对象结果不能为空");
        SalesContentUsage usage = recordUsageInternal(tenantId, actorUserId, roleCode, null, null,
                normalizeObjectType(objectType), objectId, "result", result);
        return usageRow(usage);
    }

    /**
     * 汇总当前租户内容和检查项使用次数，为后续报表分析提供稳定指标入口。
     */
    public Map<String, Object> usageMetrics(Long tenantId) {
        List<SalesContentUsage> usages = requireUsageMapper().selectList(
                new QueryWrapper<SalesContentUsage>().eq("tenant_id", tenantId));
        Map<String, Integer> actionCounts = new LinkedHashMap<>();
        Map<Long, Integer> contentCounts = new LinkedHashMap<>();
        Map<Long, Integer> checklistCounts = new LinkedHashMap<>();
        int total = 0;
        if (usages != null) {
            for (SalesContentUsage usage : usages) {
                if (usage == null || !tenantId.equals(usage.getTenantId())) {
                    continue;
                }
                total++;
                increment(actionCounts, usage.getActionType());
                increment(contentCounts, usage.getContentId());
                increment(checklistCounts, usage.getChecklistId());
            }
        }
        return row("totalUsageCount", total,
                "actionCounts", actionCounts,
                "contentCounts", contentCounts,
                "checklistCounts", checklistCounts,
                "aiGenerated", false);
    }

    /**
     * 解析并校验对象上下文，报价、合同、续约和工单都回溯到真实客户或商机权限。
     */
    private ObjectContext requireObjectContext(Long tenantId, Long actorUserId, String roleCode,
                                               String objectType, Long objectId) {
        String type = normalizeObjectType(objectType);
        if (objectId == null) {
            throw new IllegalArgumentException("对象编号不能为空");
        }
        if ("lead".equals(type)) {
            Lead lead = requireLeadMapper().selectOne(new QueryWrapper<Lead>()
                    .eq("tenant_id", tenantId).eq("id", objectId));
            if (lead == null || !dataScopeResolver.canReadOwner(
                    lead.getOwnerUserId(), tenantId, actorUserId, roleCode)) {
                throw new IllegalArgumentException("线索不存在或无权读取");
            }
            return new ObjectContext(type, objectId, lead.getOwnerUserId(), null,
                    firstText(lead.getNurtureStage(), lead.getStatus()), null);
        }
        if ("customer".equals(type)) {
            return customerContext(tenantId, actorUserId, roleCode, objectId);
        }
        if ("opportunity".equals(type)) {
            return opportunityContext(tenantId, actorUserId, roleCode, objectId);
        }
        if ("quote".equals(type)) {
            Quote quote = requireQuoteMapper().selectOne(new QueryWrapper<Quote>()
                    .eq("tenant_id", tenantId).eq("id", objectId));
            if (quote == null) {
                throw new IllegalArgumentException("报价不存在或无权读取");
            }
            ObjectContext context = opportunityContext(tenantId, actorUserId, roleCode, quote.getOpportunityId());
            return context.withObject(type, objectId, quote.getQuoteStatus());
        }
        if ("contract".equals(type) || "renewal".equals(type)) {
            Contract contract = requireContractMapper().selectOne(new QueryWrapper<Contract>()
                    .eq("tenant_id", tenantId).eq("id", objectId));
            if (contract == null) {
                throw new IllegalArgumentException("合同不存在或无权读取");
            }
            ObjectContext customer = customerContext(tenantId, actorUserId, roleCode, contract.getCustomerId());
            return customer.withObject(type, objectId, contract.getContractStatus());
        }
        Ticket ticket = requireTicketMapper().selectOne(new QueryWrapper<Ticket>()
                .eq("tenant_id", tenantId).eq("id", objectId));
        if (ticket == null) {
            throw new IllegalArgumentException("工单不存在或无权读取");
        }
        ObjectContext customer = customerContext(tenantId, actorUserId, roleCode, ticket.getCustomerId());
        return customer.withObject(type, objectId, ticket.getTicketStatus());
    }

    /**
     * 加载客户推荐上下文并执行客户对象数据范围校验。
     */
    private ObjectContext customerContext(Long tenantId, Long actorUserId, String roleCode, Long customerId) {
        Customer customer = requireCustomerMapper().selectOne(new QueryWrapper<Customer>()
                .eq("tenant_id", tenantId).eq("id", customerId));
        if (customer == null || !tenantDataScopeService.canReadObject(tenantId, actorUserId, roleCode,
                "customer", customerId, customer.getOwnerUserId())) {
            throw new IllegalArgumentException("客户不存在或无权读取");
        }
        return new ObjectContext("customer", customerId, customer.getOwnerUserId(),
                customer.getIndustry(), customer.getLifecycleStage(), customer.getCustomerType());
    }

    /**
     * 加载商机及其客户画像，并执行商机对象数据范围校验。
     */
    private ObjectContext opportunityContext(Long tenantId, Long actorUserId, String roleCode, Long opportunityId) {
        Opportunity opportunity = requireOpportunityMapper().selectOne(new QueryWrapper<Opportunity>()
                .eq("tenant_id", tenantId).eq("id", opportunityId));
        if (opportunity == null || !tenantDataScopeService.canReadObject(tenantId, actorUserId, roleCode,
                "opportunity", opportunityId, opportunity.getOwnerUserId())) {
            throw new IllegalArgumentException("商机不存在或无权读取");
        }
        Customer customer = opportunity.getCustomerId() == null ? null : requireCustomerMapper().selectOne(
                new QueryWrapper<Customer>().eq("tenant_id", tenantId).eq("id", opportunity.getCustomerId()));
        return new ObjectContext("opportunity", opportunityId, opportunity.getOwnerUserId(),
                customer == null ? null : customer.getIndustry(), opportunity.getStage(),
                customer == null ? null : customer.getCustomerType());
    }

    /**
     * 计算内容推荐原因，任一配置维度不匹配即不推荐。
     */
    private String recommendationReason(SalesContent content, ObjectContext context, String roleCode) {
        if (!matchesCsv(content.getVisibleRoles(), roleCode)
                || !matchesCsv(content.getApplicableIndustries(), context.industry)
                || !matchesCsv(content.getApplicableStages(), context.stage)
                || !matchesCsv(content.getApplicableCustomerTypes(), context.customerType)) {
            return null;
        }
        List<String> reasons = new ArrayList<>();
        addMatchedReason(reasons, content.getApplicableIndustries(), context.industry, "行业");
        addMatchedReason(reasons, content.getApplicableStages(), context.stage, "阶段");
        addMatchedReason(reasons, content.getApplicableCustomerTypes(), context.customerType, "客户类型");
        addMatchedReason(reasons, content.getVisibleRoles(), roleCode, "角色");
        return reasons.isEmpty() ? "通用内容" : String.join("、", reasons);
    }

    /**
     * 组装检查项推荐原因，便于业务人员理解为何出现该项。
     */
    private String playbookRecommendationReason(PlaybookChecklist checklist, ObjectContext context,
                                                String roleCode) {
        List<String> reasons = new ArrayList<>();
        reasons.add("场景 " + checklist.getSceneType());
        addMatchedReason(reasons, checklist.getApplicableStages(), context.stage, "阶段");
        addMatchedReason(reasons, checklist.getApplicableRoles(), roleCode, "角色");
        return String.join("、", reasons);
    }

    /**
     * 记录结构化使用动作，不保存内容正文或其他敏感字段。
     */
    private SalesContentUsage recordUsageInternal(Long tenantId, Long actorUserId, String roleCode,
                                                  Long contentId, Long checklistId, String objectType,
                                                  Long objectId, String actionType, String objectResult) {
        SalesContentUsage usage = new SalesContentUsage(null, tenantId, contentId, checklistId,
                objectType, objectId, normalizeUsageAction(actionType), actorUserId,
                requiredCode(roleCode, "角色不能为空"), optionalSafeText(objectResult, 64));
        requireUsageMapper().insert(usage);
        return usage;
    }

    /**
     * 对返回正文和说明执行敏感文本保护，发现疑似凭据时拒绝保存。
     */
    private String safeBusinessText(Object value, int maxLength, String emptyMessage) {
        String text = limitedText(value, maxLength, emptyMessage);
        if (SENSITIVE_TEXT.matcher(text).find()) {
            throw new IllegalArgumentException("内容不得包含凭据、连接串、本地路径或存储键");
        }
        return text;
    }

    /**
     * 可空文本仍执行长度与敏感内容校验。
     */
    private String optionalSafeText(Object value, int maxLength) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        if (text.length() > maxLength) {
            throw new IllegalArgumentException("文本长度不能超过 " + maxLength + " 个字符");
        }
        if (SENSITIVE_TEXT.matcher(text).find()) {
            throw new IllegalArgumentException("内容不得包含凭据、连接串、本地路径或存储键");
        }
        return text;
    }

    /**
     * 对历史存量文本执行返回时脱敏，避免旧数据中的疑似凭据或本地路径被接口输出。
     */
    private String redactedText(String value) {
        if (value == null) {
            return null;
        }
        return SENSITIVE_TEXT.matcher(value).find() ? "[REDACTED]" : value;
    }

    private Map<String, Object> contentRow(SalesContent content, String recommendationReason) {
        return row("id", content.getId(), "contentCode", content.getContentCode(),
                "contentType", content.getContentType(), "title", content.getTitle(),
                "contentBody", redactedText(content.getContentBody()),
                "applicableIndustries", splitCsv(content.getApplicableIndustries()),
                "applicableStages", splitCsv(content.getApplicableStages()),
                "applicableCustomerTypes", splitCsv(content.getApplicableCustomerTypes()),
                "visibleRoles", splitCsv(content.getVisibleRoles()),
                "enabled", Boolean.TRUE.equals(content.getEnabled()), "versionNo", content.getVersionNo(),
                "sortOrder", content.getSortOrder(), "recommendationReason", recommendationReason,
                "updatedAt", content.getUpdatedAt(), "aiGenerated", false);
    }

    private Map<String, Object> checklistRow(PlaybookChecklist checklist, String recommendationReason) {
        return row("id", checklist.getId(), "checklistCode", checklist.getChecklistCode(),
                "sceneType", checklist.getSceneType(), "title", checklist.getTitle(),
                "description", redactedText(checklist.getDescription()),
                "applicableStages", splitCsv(checklist.getApplicableStages()),
                "applicableRoles", splitCsv(checklist.getApplicableRoles()),
                "requiredFlag", Boolean.TRUE.equals(checklist.getRequiredFlag()),
                "defaultOwnerRole", checklist.getDefaultOwnerRole(), "dueDays", checklist.getDueDays(),
                "enabled", Boolean.TRUE.equals(checklist.getEnabled()), "versionNo", checklist.getVersionNo(),
                "sortOrder", checklist.getSortOrder(), "recommendationReason", recommendationReason,
                "updatedAt", checklist.getUpdatedAt());
    }

    private Map<String, Object> executionRow(PlaybookChecklist checklist, PlaybookExecution execution) {
        Map<String, Object> data = checklistRow(checklist, execution.getRecommendationReason());
        data.put("executionId", execution.getId());
        data.put("objectType", execution.getObjectType());
        data.put("objectId", execution.getObjectId());
        data.put("executionStatus", execution.getExecutionStatus());
        data.put("ownerUserId", execution.getOwnerUserId());
        data.put("dueAt", execution.getDueAt());
        data.put("skipReason", execution.getSkipReason());
        data.put("completedByUserId", execution.getCompletedByUserId());
        data.put("completedAt", execution.getCompletedAt());
        return data;
    }

    private Map<String, Object> usageRow(SalesContentUsage usage) {
        return row("id", usage.getId(), "contentId", usage.getContentId(),
                "checklistId", usage.getChecklistId(), "objectType", usage.getObjectType(),
                "objectId", usage.getObjectId(), "actionType", usage.getActionType(),
                "objectResult", usage.getObjectResult(), "createdAt", usage.getCreatedAt());
    }

    private SalesContent requireContent(Long tenantId, Long contentId) {
        SalesContent content = requireContentMapper().selectOne(new QueryWrapper<SalesContent>()
                .eq("tenant_id", tenantId).eq("id", contentId));
        if (content == null) {
            throw new IllegalArgumentException("销售内容不存在");
        }
        return content;
    }

    private PlaybookChecklist requireChecklist(Long tenantId, Long checklistId) {
        PlaybookChecklist checklist = requireChecklistMapper().selectOne(new QueryWrapper<PlaybookChecklist>()
                .eq("tenant_id", tenantId).eq("id", checklistId));
        if (checklist == null) {
            throw new IllegalArgumentException("Playbook 检查项不存在");
        }
        return checklist;
    }

    private String normalizeContentType(String value) {
        String normalized = requiredString(value, "内容类型不能为空").toLowerCase(Locale.ROOT);
        if (!CONTENT_TYPES.contains(normalized)) {
            throw new IllegalArgumentException("内容类型只能是 talk、quote、renewal 或 ticket");
        }
        return normalized;
    }

    private String normalizeSceneType(String value) {
        String normalized = requiredString(value, "场景不能为空").toLowerCase(Locale.ROOT);
        if (!SCENE_TYPES.contains(normalized)) {
            throw new IllegalArgumentException("场景只能是 stage、quote、renewal 或 ticket");
        }
        return normalized;
    }

    private String normalizeObjectType(String value) {
        String normalized = requiredString(value, "对象类型不能为空").toLowerCase(Locale.ROOT);
        if (!OBJECT_TYPES.contains(normalized)) {
            throw new IllegalArgumentException("对象类型不支持");
        }
        return normalized;
    }

    private String normalizeUsageAction(String value) {
        String normalized = requiredString(value, "使用动作不能为空").toLowerCase(Locale.ROOT);
        if (!USAGE_ACTIONS.contains(normalized)) {
            throw new IllegalArgumentException("使用动作不支持");
        }
        return normalized;
    }

    private String normalizedCsv(Object value) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        for (String part : text.replace("[", "").replace("]", "").split(",")) {
            String code = part.replace("\"", "").trim();
            if (!code.isEmpty() && !parts.contains(code)) {
                if (!code.matches("[A-Za-z0-9_.-]{1,64}")) {
                    throw new IllegalArgumentException("适用条件编码格式无效");
                }
                parts.add(code);
            }
        }
        return parts.isEmpty() ? null : String.join(",", parts);
    }

    private List<String> splitCsv(String value) {
        return value == null || value.trim().isEmpty()
                ? new ArrayList<>() : new ArrayList<>(Arrays.asList(value.split(",")));
    }

    private boolean matchesCsv(String configured, String actual) {
        if (configured == null || configured.trim().isEmpty()) {
            return true;
        }
        if (actual == null || actual.trim().isEmpty()) {
            return false;
        }
        for (String item : configured.split(",")) {
            if ("*".equals(item.trim()) || actual.trim().equalsIgnoreCase(item.trim())) {
                return true;
            }
        }
        return false;
    }

    private void addMatchedReason(List<String> reasons, String configured, String actual, String label) {
        if (configured != null && !configured.trim().isEmpty() && actual != null && !actual.trim().isEmpty()) {
            reasons.add(label + " " + actual);
        }
    }

    private LocalDateTime dueAt(Integer dueDays) {
        return dueDays == null || dueDays <= 0 ? null : LocalDateTime.now().plusDays(dueDays);
    }

    private Object param(Map<String, Object> body, String key) {
        return body == null ? null : body.get(key);
    }

    private String requiredString(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    private String limitedText(Object value, int maxLength, String message) {
        String text = requiredString(value, message);
        if (text.length() > maxLength) {
            throw new IllegalArgumentException("文本长度不能超过 " + maxLength + " 个字符");
        }
        return text;
    }

    private String requiredCode(Object value, String message) {
        String code = requiredString(value, message);
        if (!code.matches("[A-Za-z0-9_.-]{1,64}")) {
            throw new IllegalArgumentException("编码格式无效");
        }
        return code;
    }

    private String optionalCode(Object value) {
        String code = optionalString(value);
        return code == null ? null : requiredCode(code, "编码不能为空");
    }

    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private Long optionalLong(Object value) {
        String text = optionalString(value);
        return text == null ? null : Long.valueOf(text);
    }

    private int boundedInt(Object value, int defaultValue, int min, int max, String message) {
        String text = optionalString(value);
        int parsed = text == null ? defaultValue : Integer.parseInt(text);
        if (parsed < min || parsed > max) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    private boolean booleanValue(Object value, boolean defaultValue) {
        return value == null ? defaultValue
                : value instanceof Boolean ? (Boolean) value : Boolean.parseBoolean(String.valueOf(value));
    }

    private String firstText(String first, String second) {
        return first == null || first.trim().isEmpty() ? second : first;
    }

    private <K> void increment(Map<K, Integer> counts, K key) {
        if (key != null) {
            counts.put(key, counts.getOrDefault(key, 0) + 1);
        }
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail,
                            String objectType, Long objectId) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            AuditLog audit = new AuditLog(null, tenantId, actorUserId, action, detail);
            audit.markObject(objectType, objectId, "normal");
            mapper.insert(audit);
        }
    }

    private SalesContentMapper requireContentMapper() {
        SalesContentMapper mapper = contentMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("销售内容组件不可用");
        }
        return mapper;
    }

    private PlaybookChecklistMapper requireChecklistMapper() {
        PlaybookChecklistMapper mapper = checklistMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("Playbook 检查项组件不可用");
        }
        return mapper;
    }

    private PlaybookExecutionMapper requireExecutionMapper() {
        PlaybookExecutionMapper mapper = executionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("Playbook 执行组件不可用");
        }
        return mapper;
    }

    private SalesContentUsageMapper requireUsageMapper() {
        SalesContentUsageMapper mapper = usageMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("销售内容使用记录组件不可用");
        }
        return mapper;
    }

    private LeadMapper requireLeadMapper() { return required(leadMapperProvider.getIfAvailable(), "线索组件不可用"); }
    private CustomerMapper requireCustomerMapper() { return required(customerMapperProvider.getIfAvailable(), "客户组件不可用"); }
    private OpportunityMapper requireOpportunityMapper() { return required(opportunityMapperProvider.getIfAvailable(), "商机组件不可用"); }
    private QuoteMapper requireQuoteMapper() { return required(quoteMapperProvider.getIfAvailable(), "报价组件不可用"); }
    private ContractMapper requireContractMapper() { return required(contractMapperProvider.getIfAvailable(), "合同组件不可用"); }
    private TicketMapper requireTicketMapper() { return required(ticketMapperProvider.getIfAvailable(), "工单组件不可用"); }

    private <T> T required(T value, String message) {
        if (value == null) {
            throw new IllegalStateException(message);
        }
        return value;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 推荐上下文只保留内容匹配需要的非敏感业务字段。
     */
    private static final class ObjectContext {
        private final String objectType;
        private final Long objectId;
        private final Long ownerUserId;
        private final String industry;
        private final String stage;
        private final String customerType;

        private ObjectContext(String objectType, Long objectId, Long ownerUserId,
                              String industry, String stage, String customerType) {
            this.objectType = objectType;
            this.objectId = objectId;
            this.ownerUserId = ownerUserId;
            this.industry = industry;
            this.stage = stage;
            this.customerType = customerType;
        }

        /**
         * 复用客户或商机画像并替换当前对象和阶段。
         */
        private ObjectContext withObject(String objectType, Long objectId, String stage) {
            return new ObjectContext(objectType, objectId, ownerUserId, industry, stage, customerType);
        }
    }
}
