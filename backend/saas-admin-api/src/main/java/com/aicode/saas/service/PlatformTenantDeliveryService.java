package com.aicode.saas.service;

import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.auth.model.LoginLog;
import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.ReportViewMapper;
import com.aicode.saas.module.crm.mapper.TenantBusinessConfigMapper;
import com.aicode.saas.module.crm.mapper.TenantDictionaryItemMapper;
import com.aicode.saas.module.crm.mapper.TenantInitializationStatusMapper;
import com.aicode.saas.module.crm.mapper.TenantNumberingRuleMapper;
import com.aicode.saas.module.crm.mapper.TenantStageConfigMapper;
import com.aicode.saas.module.crm.model.ReportView;
import com.aicode.saas.module.crm.model.TenantBusinessConfig;
import com.aicode.saas.module.crm.model.TenantDictionaryItem;
import com.aicode.saas.module.crm.model.TenantInitializationStatus;
import com.aicode.saas.module.crm.model.TenantNumberingRule;
import com.aicode.saas.module.crm.model.TenantStageConfig;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.PlatformTenantDeliveryStatusHistoryMapper;
import com.aicode.saas.module.tenant.mapper.PlatformTenantDeliveryStatusMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.PlatformTenantDeliveryStatus;
import com.aicode.saas.module.tenant.model.PlatformTenantDeliveryStatusHistory;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.support.PlatformAuditWriter;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台租户交付状态服务，负责平台侧内部交付阶段流转、历史留痕和审计写入。
 */
@Service
public class PlatformTenantDeliveryService {
    private static final List<String> DELIVERY_STATUSES = Arrays.asList(
            "pending_initialization",
            "initialized",
            "pending_training",
            "trial",
            "production",
            "suspended",
            "archived"
    );

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PlatformTenantDeliveryStatusMapper> statusMapperProvider;
    private final ObjectProvider<PlatformTenantDeliveryStatusHistoryMapper> historyMapperProvider;
    private final PlatformAuditWriter platformAuditWriter;
    private final RbacPermissionService rbacPermissionService;
    private final ObjectProvider<TenantInitializationStatusMapper> initializationStatusMapperProvider;
    private final ObjectProvider<TenantDictionaryItemMapper> dictionaryMapperProvider;
    private final ObjectProvider<TenantStageConfigMapper> stageMapperProvider;
    private final ObjectProvider<TenantNumberingRuleMapper> numberingRuleMapperProvider;
    private final ObjectProvider<TenantBusinessConfigMapper> businessConfigMapperProvider;
    private final ObjectProvider<ReportViewMapper> reportViewMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<LoginLogMapper> loginLogMapperProvider;

    /**
     * 注入交付状态服务依赖，平台权限、租户存在性、状态当前值和历史记录都在服务端统一处理。
     */
    public PlatformTenantDeliveryService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                         ObjectProvider<PlatformTenantDeliveryStatusMapper> statusMapperProvider,
                                         ObjectProvider<PlatformTenantDeliveryStatusHistoryMapper> historyMapperProvider,
                                         ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                         RbacPermissionService rbacPermissionService) {
        this(tenantMapperProvider, statusMapperProvider, historyMapperProvider, auditLogMapperProvider,
                rbacPermissionService, null, null, null, null, null, null, null, null, null);
    }

    /**
     * 注入交付聚合所需依赖，读取配置和管理员状态时只做平台运营聚合，不返回配置明细。
     */
    @Autowired
    public PlatformTenantDeliveryService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                         ObjectProvider<PlatformTenantDeliveryStatusMapper> statusMapperProvider,
                                         ObjectProvider<PlatformTenantDeliveryStatusHistoryMapper> historyMapperProvider,
                                         ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                         RbacPermissionService rbacPermissionService,
                                         ObjectProvider<TenantInitializationStatusMapper> initializationStatusMapperProvider,
                                         ObjectProvider<TenantDictionaryItemMapper> dictionaryMapperProvider,
                                         ObjectProvider<TenantStageConfigMapper> stageMapperProvider,
                                         ObjectProvider<TenantNumberingRuleMapper> numberingRuleMapperProvider,
                                         ObjectProvider<TenantBusinessConfigMapper> businessConfigMapperProvider,
                                         ObjectProvider<ReportViewMapper> reportViewMapperProvider,
                                         ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                         ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                         ObjectProvider<LoginLogMapper> loginLogMapperProvider) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.statusMapperProvider = statusMapperProvider;
        this.historyMapperProvider = historyMapperProvider;
        this.platformAuditWriter = new PlatformAuditWriter(auditLogMapperProvider);
        this.rbacPermissionService = rbacPermissionService;
        this.initializationStatusMapperProvider = initializationStatusMapperProvider;
        this.dictionaryMapperProvider = dictionaryMapperProvider;
        this.stageMapperProvider = stageMapperProvider;
        this.numberingRuleMapperProvider = numberingRuleMapperProvider;
        this.businessConfigMapperProvider = businessConfigMapperProvider;
        this.reportViewMapperProvider = reportViewMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.loginLogMapperProvider = loginLogMapperProvider;
    }

    /**
     * 变更平台租户交付阶段，只更新平台内部交付状态并写入历史和审计，不触发计费或外部通知。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> changeDeliveryStatus(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                                    Long tenantId, Map<String, Object> body) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        String deliveryStatus = normalizeDeliveryStatus(firstPresent(body, "deliveryStatus", "status"));
        String reason = stringValue(firstPresent(body, "reason", "statusReason"), "交付状态变更原因不能为空");
        PlatformTenantDeliveryStatusMapper statusMapper = requireStatusMapper();
        PlatformTenantDeliveryStatusHistoryMapper historyMapper = requireHistoryMapper();
        PlatformTenantDeliveryStatus current = currentDeliveryStatus(statusMapper, tenant.getId());
        String previousStatus = current == null ? null : current.getDeliveryStatus();

        if (current == null) {
            current = new PlatformTenantDeliveryStatus(null, tenant.getId(), deliveryStatus, null, reason, actorUserId);
            statusMapper.insert(current);
        } else {
            current.changeDeliveryStatus(deliveryStatus, reason, actorUserId);
            statusMapper.updateById(current);
        }
        PlatformTenantDeliveryStatusHistory history = new PlatformTenantDeliveryStatusHistory(null, tenant.getId(),
                previousStatus, deliveryStatus, reason, actorUserId);
        historyMapper.insert(history);
        writeDeliveryStatusAudit(actorUserId, tenant.getId(), previousStatus, deliveryStatus, reason);
        return deliveryStatusRow(current);
    }

    /**
     * 查询平台租户交付状态流转历史，返回平台运营所需的状态、原因和操作者聚合字段。
     */
    public List<Map<String, Object>> deliveryStatusHistory(String actorRoleScope, String actorRoleCode, Long tenantId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        List<PlatformTenantDeliveryStatusHistory> histories = requireHistoryMapper().selectList(
                new QueryWrapper<PlatformTenantDeliveryStatusHistory>()
                        .eq("tenant_id", tenant.getId())
                        .orderByDesc("changed_at")
                        .last("limit 200"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (histories == null) {
            return rows;
        }
        for (PlatformTenantDeliveryStatusHistory history : histories) {
            rows.add(historyRow(history));
        }
        return rows;
    }

    /**
     * 汇总租户初始化、配置类别完整度、管理员登录和关键模块启用状态，供平台交付工作台读取。
     */
    public Map<String, Object> deliveryReadinessSummary(String actorRoleScope, String actorRoleCode, Long tenantId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        return deliveryReadinessSummaryRow(tenant);
    }

    /**
     * 查询平台交付工作台行，筛选条件只作用于平台运营聚合字段。
     */
    public List<Map<String, Object>> deliveryWorkbenchRows(String actorRoleScope, String actorRoleCode,
                                                           String deliveryStatus, String riskStatus,
                                                           String createdStartTime, String createdEndTime,
                                                           Long operatorUserId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        String normalizedDeliveryStatus = normalizeOptionalDeliveryStatus(deliveryStatus);
        String normalizedRiskStatus = normalizeRiskStatus(riskStatus);
        LocalDateTime parsedStartTime = parseFilterTime(createdStartTime);
        LocalDateTime parsedEndTime = parseFilterTime(createdEndTime);
        List<Tenant> tenants = requireTenantMapper().selectList(new QueryWrapper<Tenant>().orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (tenants == null) {
            return rows;
        }
        for (Tenant tenant : tenants) {
            if (!isTenantCreatedInRange(tenant, parsedStartTime, parsedEndTime)) {
                continue;
            }
            PlatformTenantDeliveryStatus current = loadCurrentDeliveryStatus(tenant.getId());
            String currentDeliveryStatus = current == null ? "pending_initialization" : current.getDeliveryStatus();
            if (normalizedDeliveryStatus != null && !normalizedDeliveryStatus.equals(currentDeliveryStatus)) {
                continue;
            }
            if (operatorUserId != null && !operatorUserId.equals(current == null ? null : current.getChangedByUserId())) {
                continue;
            }
            Map<String, Object> summary = deliveryReadinessSummaryRow(tenant);
            String rowRiskStatus = deriveRiskStatus(currentDeliveryStatus, summary);
            if (normalizedRiskStatus != null && !normalizedRiskStatus.equals(rowRiskStatus)) {
                continue;
            }
            rows.add(deliveryWorkbenchRow(tenant, current, currentDeliveryStatus, rowRiskStatus, summary));
        }
        return rows;
    }

    /**
     * 生成单租户交付准备度摘要，供详情接口和工作台列表复用。
     */
    private Map<String, Object> deliveryReadinessSummaryRow(Tenant tenant) {
        TenantInitializationStatus initializationStatus = loadInitializationStatus(tenant.getId());
        List<Map<String, Object>> categories = configurationCategories(tenant.getId());
        Map<String, Object> administrator = administratorSummary(tenant.getId());
        List<String> suggestions = deliveryReadinessSuggestions(initializationStatus, categories, administrator);
        int completedCategoryCount = completedCategoryCount(categories);
        int totalCategoryCount = categories.size();
        int completionPercent = totalCategoryCount == 0 ? 0 : completedCategoryCount * 100 / totalCategoryCount;
        return row(
                "tenantId", tenant.getId(),
                "initializationTemplateVersion", initializationStatus == null ? "v1" : initializationStatus.getTemplateVersion(),
                "initializationStatus", initializationStatus == null ? "pending" : initializationStatus.getStatus(),
                "initializationCreatedCount", initializationStatus == null ? 0 : initializationStatus.getCreatedCount(),
                "initializationSkippedCount", initializationStatus == null ? 0 : initializationStatus.getSkippedCount(),
                "initializationLastError", initializationStatus == null ? null : initializationStatus.getLastError(),
                "defaultConfigApplied", defaultConfigApplied(initializationStatus, completedCategoryCount, totalCategoryCount),
                "configurationCategories", categories,
                "completedConfigCategoryCount", completedCategoryCount,
                "totalConfigCategoryCount", totalCategoryCount,
                "configurationCoverageCount", configurationCoverageCount(categories),
                "configurationCompletionPercent", completionPercent,
                "configurationStatus", completedCategoryCount == totalCategoryCount ? "complete" : "incomplete",
                "keyModules", keyModuleSummary(categories),
                "administratorStatus", administrator.get("administratorStatus"),
                "activeAdminCount", administrator.get("activeAdminCount"),
                "adminEverLoggedIn", administrator.get("adminEverLoggedIn"),
                "suggestions", suggestions
        );
    }

    /**
     * 将租户、当前交付状态和准备度摘要转换为工作台列表行。
     */
    private Map<String, Object> deliveryWorkbenchRow(Tenant tenant, PlatformTenantDeliveryStatus current,
                                                     String deliveryStatus, String riskStatus,
                                                     Map<String, Object> summary) {
        return row(
                "tenantId", tenant.getId(),
                "tenantName", tenant.getName(),
                "deliveryStatus", deliveryStatus,
                "previousStatus", current == null ? null : current.getPreviousStatus(),
                "initializationStatus", summary.get("initializationStatus"),
                "configurationCompletionPercent", summary.get("configurationCompletionPercent"),
                "administratorStatus", summary.get("administratorStatus"),
                "riskStatus", riskStatus,
                "recentOperation", current == null ? null : current.getReason(),
                "operatorUserId", current == null ? null : current.getChangedByUserId(),
                "changedAt", current == null ? null : current.getChangedAt(),
                "createdAt", tenant.getCreatedAt()
        );
    }

    /**
     * 校验调用者必须来自平台后台，并具备平台租户管理权限。
     */
    private void requirePlatformTenantManagePermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("当前角色无权访问平台租户交付状态");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), "platform.tenant.manage");
    }

    /**
     * 查询并校验目标租户存在，交付状态必须绑定真实租户而不是任意编号。
     */
    private Tenant requireTenant(Long tenantId) {
        if (tenantId == null) {
            throw new IllegalArgumentException("租户ID不能为空");
        }
        Tenant tenant = requireTenantMapper().selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        return tenant;
    }

    /**
     * 读取当前交付状态，缺失时由变更入口创建首条当前状态记录。
     */
    private PlatformTenantDeliveryStatus currentDeliveryStatus(PlatformTenantDeliveryStatusMapper statusMapper,
                                                               Long tenantId) {
        return statusMapper.selectOne(new QueryWrapper<PlatformTenantDeliveryStatus>().eq("tenant_id", tenantId));
    }

    /**
     * 读取当前交付状态，Mapper 缺失时按待初始化展示。
     */
    private PlatformTenantDeliveryStatus loadCurrentDeliveryStatus(Long tenantId) {
        PlatformTenantDeliveryStatusMapper mapper = statusMapper();
        if (mapper == null) {
            return null;
        }
        return currentDeliveryStatus(mapper, tenantId);
    }

    /**
     * 读取租户初始化状态，缺失时按待初始化处理。
     */
    private TenantInitializationStatus loadInitializationStatus(Long tenantId) {
        TenantInitializationStatusMapper mapper = initializationStatusMapper();
        if (mapper == null) {
            return null;
        }
        return mapper.selectOne(new QueryWrapper<TenantInitializationStatus>().eq("tenant_id", tenantId));
    }

    /**
     * 生成配置类别完整度，只返回类别和数量，不读取或返回具体配置值。
     */
    private List<Map<String, Object>> configurationCategories(Long tenantId) {
        List<Map<String, Object>> categories = new ArrayList<>();
        categories.add(configurationCategory("dictionary", countDictionaries(tenantId), 10L));
        categories.add(configurationCategory("stage", countStages(tenantId), 11L));
        categories.add(configurationCategory("numbering_rule", countNumberingRules(tenantId), 4L));
        categories.add(configurationCategory("business_rule", countBusinessRules(tenantId), 5L));
        categories.add(configurationCategory("report_view", countReportViews(tenantId), 2L));
        return categories;
    }

    /**
     * 构造单个配置类别摘要，完整度按平台默认模板的类别数量评估。
     */
    private Map<String, Object> configurationCategory(String category, Long presentCount, Long expectedCount) {
        long present = presentCount == null ? 0L : presentCount;
        long expected = expectedCount == null ? 0L : expectedCount;
        return row(
                "category", category,
                "presentCount", present,
                "expectedCount", expected,
                "complete", expected > 0 && present >= expected
        );
    }

    /**
     * 统计租户字典项数量，只按数量判断类别完整度，不返回字典名称和编码。
     */
    private Long countDictionaries(Long tenantId) {
        TenantDictionaryItemMapper mapper = dictionaryMapper();
        if (mapper == null) {
            return 0L;
        }
        return mapper.selectCount(new QueryWrapper<TenantDictionaryItem>().eq("tenant_id", tenantId).eq("enabled", true));
    }

    /**
     * 统计租户阶段配置数量，只返回聚合计数。
     */
    private Long countStages(Long tenantId) {
        TenantStageConfigMapper mapper = stageMapper();
        if (mapper == null) {
            return 0L;
        }
        return mapper.selectCount(new QueryWrapper<TenantStageConfig>().eq("tenant_id", tenantId).eq("enabled", true));
    }

    /**
     * 统计租户自动编号规则数量，缺失时提示平台运营补齐。
     */
    private Long countNumberingRules(Long tenantId) {
        TenantNumberingRuleMapper mapper = numberingRuleMapper();
        if (mapper == null) {
            return 0L;
        }
        return mapper.selectCount(new QueryWrapper<TenantNumberingRule>().eq("tenant_id", tenantId).eq("enabled", true));
    }

    /**
     * 统计租户业务规则配置数量，只限定业务规则类别。
     */
    private Long countBusinessRules(Long tenantId) {
        TenantBusinessConfigMapper mapper = businessConfigMapper();
        if (mapper == null) {
            return 0L;
        }
        return mapper.selectCount(new QueryWrapper<TenantBusinessConfig>()
                .eq("tenant_id", tenantId)
                .eq("config_category", "business_rule")
                .eq("enabled", true));
    }

    /**
     * 统计租户共享默认报表视图数量，不返回筛选条件和字段配置。
     */
    private Long countReportViews(Long tenantId) {
        ReportViewMapper mapper = reportViewMapper();
        if (mapper == null) {
            return 0L;
        }
        return mapper.selectCount(new QueryWrapper<ReportView>().eq("tenant_id", tenantId).eq("shared", true));
    }

    /**
     * 汇总管理员账号和首次登录状态，不返回管理员姓名、邮箱或登录来源。
     */
    private Map<String, Object> administratorSummary(Long tenantId) {
        List<TenantMember> members = adminMembers(tenantId);
        List<Long> activeAdminUserIds = new ArrayList<>();
        for (TenantMember member : members) {
            if (member == null || !"active".equals(optionalString(member.getStatus()))) {
                continue;
            }
            UserAccount user = userAccount(member.getUserId());
            if (user == null || "active".equals(optionalString(user.getStatus()))) {
                activeAdminUserIds.add(member.getUserId());
            }
        }
        boolean loggedIn = adminLoginCount(tenantId, activeAdminUserIds) > 0L;
        String status;
        if (activeAdminUserIds.isEmpty()) {
            status = "missing";
        } else if (loggedIn) {
            status = "active_logged_in";
        } else {
            status = "active_not_logged_in";
        }
        return row(
                "administratorStatus", status,
                "activeAdminCount", activeAdminUserIds.size(),
                "adminEverLoggedIn", loggedIn
        );
    }

    /**
     * 查询租户管理员成员关系，管理员口径限定 owner、admin 和 tenant_admin。
     */
    private List<TenantMember> adminMembers(Long tenantId) {
        TenantMemberMapper mapper = tenantMemberMapper();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<TenantMember> members = mapper.selectList(new QueryWrapper<TenantMember>()
                .eq("tenant_id", tenantId)
                .in("role_code", Arrays.asList("owner", "admin", "tenant_admin")));
        return members == null ? new ArrayList<>() : members;
    }

    /**
     * 查询用户账号状态，仅用于判断管理员账号是否可用，不向响应暴露账号明细。
     */
    private UserAccount userAccount(Long userId) {
        UserAccountMapper mapper = userAccountMapper();
        if (mapper == null || userId == null) {
            return null;
        }
        return mapper.selectById(userId);
    }

    /**
     * 统计管理员成功登录次数，只返回是否登录过的布尔结果。
     */
    private Long adminLoginCount(Long tenantId, List<Long> adminUserIds) {
        LoginLogMapper mapper = loginLogMapper();
        if (mapper == null || adminUserIds == null || adminUserIds.isEmpty()) {
            return 0L;
        }
        return mapper.selectCount(new QueryWrapper<LoginLog>()
                .eq("tenant_id", tenantId)
                .eq("login_result", "success")
                .in("actor_user_id", adminUserIds));
    }

    /**
     * 汇总关键模块启用情况，每个值只表示该配置类别是否已有可用配置。
     */
    private Map<String, Object> keyModuleSummary(List<Map<String, Object>> categories) {
        Map<String, Boolean> byCategory = new LinkedHashMap<>();
        for (Map<String, Object> category : categories) {
            byCategory.put(String.valueOf(category.get("category")),
                    ((Number) category.get("presentCount")).longValue() > 0L);
        }
        return row(
                "dictionaryConfigured", byCategory.getOrDefault("dictionary", false),
                "stageConfigured", byCategory.getOrDefault("stage", false),
                "numberingRuleConfigured", byCategory.getOrDefault("numbering_rule", false),
                "businessRuleConfigured", byCategory.getOrDefault("business_rule", false),
                "reportViewConfigured", byCategory.getOrDefault("report_view", false)
        );
    }

    /**
     * 根据初始化、配置和管理员状态生成平台运营处理建议。
     */
    private List<String> deliveryReadinessSuggestions(TenantInitializationStatus initializationStatus,
                                                      List<Map<String, Object>> categories,
                                                      Map<String, Object> administrator) {
        List<String> suggestions = new ArrayList<>();
        String status = initializationStatus == null ? "pending" : initializationStatus.getStatus();
        if ("failed".equals(status)) {
            suggestions.add("重新执行租户初始化模板并查看失败组件");
        } else if ("pending".equals(status)) {
            suggestions.add("执行租户初始化模板并确认默认配置应用结果");
        }
        if (completedCategoryCount(categories) < categories.size()) {
            suggestions.add("补齐自动编号规则、默认报表视图等缺失配置类别");
        }
        String administratorStatus = String.valueOf(administrator.get("administratorStatus"));
        if ("missing".equals(administratorStatus)) {
            suggestions.add("创建或启用租户管理员账号");
        } else if ("active_not_logged_in".equals(administratorStatus)) {
            suggestions.add("联系租户管理员完成首次登录");
        }
        return suggestions;
    }

    /**
     * 计算已完成的配置类别数量。
     */
    private int completedCategoryCount(List<Map<String, Object>> categories) {
        int completed = 0;
        for (Map<String, Object> category : categories) {
            if (Boolean.TRUE.equals(category.get("complete"))) {
                completed++;
            }
        }
        return completed;
    }

    /**
     * 汇总所有配置类别已有配置数量，供平台工作台展示覆盖规模。
     */
    private long configurationCoverageCount(List<Map<String, Object>> categories) {
        long total = 0L;
        for (Map<String, Object> category : categories) {
            total += ((Number) category.get("presentCount")).longValue();
        }
        return total;
    }

    /**
     * 判断默认配置是否已应用完成，初始化成功且配置类别齐全才视为完成。
     */
    private boolean defaultConfigApplied(TenantInitializationStatus initializationStatus,
                                         int completedCategoryCount, int totalCategoryCount) {
        return initializationStatus != null
                && "success".equals(initializationStatus.getStatus())
                && totalCategoryCount > 0
                && completedCategoryCount == totalCategoryCount;
    }

    /**
     * 写入平台交付状态审计，详情明确本动作不会触发计费、合同或外部通知。
     */
    private void writeDeliveryStatusAudit(Long actorUserId, Long tenantId, String previousStatus,
                                          String deliveryStatus, String reason) {
        platformAuditWriter.write(actorUserId, "tenant.delivery_status_changed",
                "平台租户 " + tenantId + " 交付状态由 " + statusText(previousStatus)
                        + " 更新为 " + deliveryStatus + "，原因=" + reason
                        + "；仅更新内部交付状态，不触发计费、合同或外部通知");
    }

    /**
     * 将当前交付状态转换为接口读模型，避免上层直接依赖数据库模型字段。
     */
    private Map<String, Object> deliveryStatusRow(PlatformTenantDeliveryStatus status) {
        return row(
                "tenantId", status.getTenantId(),
                "deliveryStatus", status.getDeliveryStatus(),
                "previousStatus", status.getPreviousStatus(),
                "reason", status.getReason(),
                "changedByUserId", status.getChangedByUserId(),
                "changedAt", status.getChangedAt()
        );
    }

    /**
     * 将交付状态历史转换为平台只读列表字段。
     */
    private Map<String, Object> historyRow(PlatformTenantDeliveryStatusHistory history) {
        return row(
                "id", history.getId(),
                "tenantId", history.getTenantId(),
                "fromStatus", history.getFromStatus(),
                "toStatus", history.getToStatus(),
                "reason", history.getReason(),
                "changedByUserId", history.getChangedByUserId(),
                "changedAt", history.getChangedAt()
        );
    }

    /**
     * 校验交付状态枚举，避免真实支付或外部合同状态混入内部交付流程。
     */
    private String normalizeDeliveryStatus(Object value) {
        String deliveryStatus = stringValue(value, "交付状态不能为空");
        if (!DELIVERY_STATUSES.contains(deliveryStatus)) {
            throw new IllegalArgumentException("交付状态不合法");
        }
        return deliveryStatus;
    }

    /**
     * 校验可选交付状态筛选值，空值表示不过滤。
     */
    private String normalizeOptionalDeliveryStatus(Object value) {
        String deliveryStatus = optionalString(value);
        if (deliveryStatus == null) {
            return null;
        }
        if (!DELIVERY_STATUSES.contains(deliveryStatus)) {
            throw new IllegalArgumentException("交付状态不合法");
        }
        return deliveryStatus;
    }

    /**
     * 校验风险状态筛选值，风险只来自平台聚合判断。
     */
    private String normalizeRiskStatus(Object value) {
        String riskStatus = optionalString(value);
        if (riskStatus == null) {
            return null;
        }
        if ("high".equals(riskStatus) || "medium".equals(riskStatus) || "low".equals(riskStatus)) {
            return riskStatus;
        }
        throw new IllegalArgumentException("风险状态不合法");
    }

    /**
     * 从聚合状态推导工作台风险等级，不读取租户业务明细。
     */
    private String deriveRiskStatus(String deliveryStatus, Map<String, Object> summary) {
        String initializationStatus = String.valueOf(summary.get("initializationStatus"));
        String administratorStatus = String.valueOf(summary.get("administratorStatus"));
        String configurationStatus = String.valueOf(summary.get("configurationStatus"));
        if ("failed".equals(initializationStatus)
                || "missing".equals(administratorStatus)
                || "suspended".equals(deliveryStatus)
                || "archived".equals(deliveryStatus)) {
            return "high";
        }
        if ("pending".equals(initializationStatus)
                || "incomplete".equals(configurationStatus)
                || "active_not_logged_in".equals(administratorStatus)
                || "pending_initialization".equals(deliveryStatus)
                || "pending_training".equals(deliveryStatus)) {
            return "medium";
        }
        return "low";
    }

    /**
     * 解析工作台时间筛选，兼容日期时间字符串。
     */
    private LocalDateTime parseFilterTime(String value) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            return LocalDateTime.parse(text.replace(" ", "T"));
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("创建时间格式不正确");
        }
    }

    /**
     * 判断租户创建时间是否落在筛选范围内。
     */
    private boolean isTenantCreatedInRange(Tenant tenant, LocalDateTime startTime, LocalDateTime endTime) {
        LocalDateTime createdAt = tenant.getCreatedAt();
        if (startTime != null && (createdAt == null || createdAt.isBefore(startTime))) {
            return false;
        }
        return endTime == null || (createdAt != null && !createdAt.isAfter(endTime));
    }

    /**
     * 读取必填字符串参数，并限制长度适配数据库字段。
     */
    private String stringValue(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        if (text.length() > 500) {
            throw new IllegalArgumentException("交付状态变更原因不能超过500个字符");
        }
        return text;
    }

    /**
     * 读取第一个存在的请求字段，兼容前端状态字段命名调整。
     */
    private Object firstPresent(Map<String, Object> body, String... keys) {
        if (body == null || keys == null) {
            return null;
        }
        for (String key : keys) {
            if (body.containsKey(key)) {
                return body.get(key);
            }
        }
        return null;
    }

    /**
     * 将空白文本统一规整为空值，避免权限和状态字段出现空字符串。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 获取租户 Mapper，交付状态必须绑定真实企业租户。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            throw new IllegalStateException("租户查询组件不可用");
        }
        return tenantMapper;
    }

    /**
     * 获取交付状态 Mapper，当前状态写入必须落到独立平台运营表。
     */
    private PlatformTenantDeliveryStatusMapper requireStatusMapper() {
        PlatformTenantDeliveryStatusMapper mapper = statusMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("交付状态组件不可用");
        }
        return mapper;
    }

    /**
     * 获取交付状态 Mapper，缺失时工作台按未设置状态展示。
     */
    private PlatformTenantDeliveryStatusMapper statusMapper() {
        return statusMapperProvider == null ? null : statusMapperProvider.getIfAvailable();
    }

    /**
     * 获取初始化状态 Mapper，缺失时聚合结果按待初始化处理。
     */
    private TenantInitializationStatusMapper initializationStatusMapper() {
        return initializationStatusMapperProvider == null ? null : initializationStatusMapperProvider.getIfAvailable();
    }

    /**
     * 获取字典 Mapper，缺失时字典完成度按 0 处理。
     */
    private TenantDictionaryItemMapper dictionaryMapper() {
        return dictionaryMapperProvider == null ? null : dictionaryMapperProvider.getIfAvailable();
    }

    /**
     * 获取阶段 Mapper，缺失时阶段完成度按 0 处理。
     */
    private TenantStageConfigMapper stageMapper() {
        return stageMapperProvider == null ? null : stageMapperProvider.getIfAvailable();
    }

    /**
     * 获取编号规则 Mapper，缺失时编号规则完成度按 0 处理。
     */
    private TenantNumberingRuleMapper numberingRuleMapper() {
        return numberingRuleMapperProvider == null ? null : numberingRuleMapperProvider.getIfAvailable();
    }

    /**
     * 获取业务配置 Mapper，缺失时业务规则完成度按 0 处理。
     */
    private TenantBusinessConfigMapper businessConfigMapper() {
        return businessConfigMapperProvider == null ? null : businessConfigMapperProvider.getIfAvailable();
    }

    /**
     * 获取报表视图 Mapper，缺失时默认报表视图完成度按 0 处理。
     */
    private ReportViewMapper reportViewMapper() {
        return reportViewMapperProvider == null ? null : reportViewMapperProvider.getIfAvailable();
    }

    /**
     * 获取租户成员 Mapper，缺失时管理员状态按缺失处理。
     */
    private TenantMemberMapper tenantMemberMapper() {
        return tenantMemberMapperProvider == null ? null : tenantMemberMapperProvider.getIfAvailable();
    }

    /**
     * 获取用户账号 Mapper，缺失时仅依据成员状态判断管理员是否存在。
     */
    private UserAccountMapper userAccountMapper() {
        return userAccountMapperProvider == null ? null : userAccountMapperProvider.getIfAvailable();
    }

    /**
     * 获取登录日志 Mapper，缺失时管理员登录状态按未登录处理。
     */
    private LoginLogMapper loginLogMapper() {
        return loginLogMapperProvider == null ? null : loginLogMapperProvider.getIfAvailable();
    }

    /**
     * 获取交付历史 Mapper，状态流转必须写入可追溯历史。
     */
    private PlatformTenantDeliveryStatusHistoryMapper requireHistoryMapper() {
        PlatformTenantDeliveryStatusHistoryMapper mapper = historyMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("交付状态历史组件不可用");
        }
        return mapper;
    }

    /**
     * 将空上一状态转换为审计可读文本。
     */
    private String statusText(String status) {
        return status == null ? "未设置" : status;
    }

    /**
     * 构造保持插入顺序的返回行，便于前端和单元测试稳定读取字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
