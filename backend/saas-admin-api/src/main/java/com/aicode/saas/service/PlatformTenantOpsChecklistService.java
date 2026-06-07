package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.auth.model.LoginLog;
import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.mapper.ReportViewMapper;
import com.aicode.saas.module.crm.mapper.TenantBusinessConfigMapper;
import com.aicode.saas.module.crm.mapper.TenantDictionaryItemMapper;
import com.aicode.saas.module.crm.mapper.TenantInitializationStatusMapper;
import com.aicode.saas.module.crm.mapper.TenantNumberingRuleMapper;
import com.aicode.saas.module.crm.mapper.TenantStageConfigMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.module.crm.model.ReportView;
import com.aicode.saas.module.crm.model.TenantBusinessConfig;
import com.aicode.saas.module.crm.model.TenantDictionaryItem;
import com.aicode.saas.module.crm.model.TenantInitializationStatus;
import com.aicode.saas.module.crm.model.TenantNumberingRule;
import com.aicode.saas.module.crm.model.TenantStageConfig;
import com.aicode.saas.module.rbac.mapper.RolePermissionMapper;
import com.aicode.saas.module.rbac.model.RolePermission;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台租户运维检查清单服务，生成只读检查项供平台运营排查交付风险。
 */
@Service
public class PlatformTenantOpsChecklistService {
    private static final long ATTACHMENT_QUOTA_WARNING_BYTES = 512L * 1024L * 1024L;
    private static final List<String> REQUIRED_TENANT_PERMISSIONS = Arrays.asList(
            "member.manage",
            "crm.customer.manage",
            "crm.opportunity.manage"
    );

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<TenantInitializationStatusMapper> initializationStatusMapperProvider;
    private final ObjectProvider<TenantDictionaryItemMapper> dictionaryMapperProvider;
    private final ObjectProvider<TenantStageConfigMapper> stageMapperProvider;
    private final ObjectProvider<TenantNumberingRuleMapper> numberingRuleMapperProvider;
    private final ObjectProvider<TenantBusinessConfigMapper> businessConfigMapperProvider;
    private final ObjectProvider<ReportViewMapper> reportViewMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<LoginLogMapper> loginLogMapperProvider;
    private final ObjectProvider<RolePermissionMapper> rolePermissionMapperProvider;
    private final ObjectProvider<AttachmentMapper> attachmentMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入运维检查清单依赖，所有检查仅查询聚合状态，不修改租户配置或业务数据。
     */
    @Autowired
    public PlatformTenantOpsChecklistService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                             ObjectProvider<TenantInitializationStatusMapper> initializationStatusMapperProvider,
                                             ObjectProvider<TenantDictionaryItemMapper> dictionaryMapperProvider,
                                             ObjectProvider<TenantStageConfigMapper> stageMapperProvider,
                                             ObjectProvider<TenantNumberingRuleMapper> numberingRuleMapperProvider,
                                             ObjectProvider<TenantBusinessConfigMapper> businessConfigMapperProvider,
                                             ObjectProvider<ReportViewMapper> reportViewMapperProvider,
                                             ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                             ObjectProvider<LoginLogMapper> loginLogMapperProvider,
                                             ObjectProvider<RolePermissionMapper> rolePermissionMapperProvider,
                                             ObjectProvider<AttachmentMapper> attachmentMapperProvider,
                                             ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                             RbacPermissionService rbacPermissionService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.initializationStatusMapperProvider = initializationStatusMapperProvider;
        this.dictionaryMapperProvider = dictionaryMapperProvider;
        this.stageMapperProvider = stageMapperProvider;
        this.numberingRuleMapperProvider = numberingRuleMapperProvider;
        this.businessConfigMapperProvider = businessConfigMapperProvider;
        this.reportViewMapperProvider = reportViewMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.loginLogMapperProvider = loginLogMapperProvider;
        this.rolePermissionMapperProvider = rolePermissionMapperProvider;
        this.attachmentMapperProvider = attachmentMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 查询单租户运维检查清单，返回平台可展示的检查状态、影响和建议动作。
     */
    public List<Map<String, Object>> tenantOpsChecklist(String actorRoleScope, String actorRoleCode, Long tenantId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(initializationCheck(tenant.getId()));
        rows.add(defaultConfigCheck(tenant.getId()));
        rows.add(administratorLoginCheck(tenant.getId()));
        rows.add(keyPermissionCheck());
        rows.add(capacityCheck(tenant.getId()));
        rows.add(abnormalOperationCheck(tenant.getId()));
        return rows;
    }

    /**
     * 检查租户初始化状态，失败或未记录都只给运营建议，不返回失败明细原文。
     */
    private Map<String, Object> initializationCheck(Long tenantId) {
        TenantInitializationStatus status = loadInitializationStatus(tenantId);
        if (status == null) {
            return checklistRow("initialization", "warning", "初始化状态未记录，默认配置可能未应用",
                    "重新执行初始化模板并确认默认数据生成结果");
        }
        if ("failed".equals(status.getStatus())) {
            return checklistRow("initialization", "risk", "初始化失败会阻断默认配置和基础数据应用",
                    "检查初始化组件并重试租户初始化模板");
        }
        if ("success".equals(status.getStatus())) {
            return checklistRow("initialization", "pass", "初始化模板已完成",
                    "无需处理，后续关注配置和使用情况");
        }
        return checklistRow("initialization", "warning", "初始化仍在待处理状态",
                "确认初始化任务是否需要重试或人工介入");
    }

    /**
     * 检查默认配置类别完整度，只按类别数量判断，不返回配置键值或筛选条件。
     */
    private Map<String, Object> defaultConfigCheck(Long tenantId) {
        int completed = 0;
        completed += countDictionaries(tenantId) >= 10L ? 1 : 0;
        completed += countStages(tenantId) >= 11L ? 1 : 0;
        completed += countNumberingRules(tenantId) >= 4L ? 1 : 0;
        completed += countBusinessRules(tenantId) >= 5L ? 1 : 0;
        completed += countReportViews(tenantId) >= 2L ? 1 : 0;
        if (completed == 5) {
            return checklistRow("default_config", "pass", "默认配置类别完整",
                    "无需处理，保持配置版本审计");
        }
        return checklistRow("default_config", "warning", "默认配置类别不完整，可能影响租户首用体验",
                "补齐字典、阶段、编号、业务规则和默认报表视图");
    }

    /**
     * 检查租户管理员是否已完成登录，避免账号已创建但租户无人使用。
     */
    private Map<String, Object> administratorLoginCheck(Long tenantId) {
        long adminCount = countTenantAdministrators(tenantId);
        if (adminCount <= 0) {
            return checklistRow("administrator_login", "risk", "未发现启用的租户管理员",
                    "先为租户分配 owner 或 tenant_admin 成员");
        }
        LoginLog latestLogin = latestTenantLogin(tenantId);
        if (latestLogin == null) {
            return checklistRow("administrator_login", "warning", "管理员账号尚未成功登录",
                    "联系租户管理员完成首次登录");
        }
        return checklistRow("administrator_login", "pass", "管理员已成功登录",
                "无需处理，继续关注活跃频率");
    }

    /**
     * 检查核心租户角色权限是否存在，防止默认 RBAC 未初始化导致业务入口不可用。
     */
    private Map<String, Object> keyPermissionCheck() {
        RolePermissionMapper mapper = rolePermissionMapper();
        long assignedCount = mapper == null ? 0L : safeCount(mapper.selectCount(new QueryWrapper<RolePermission>()
                .eq("role_scope", "tenant")
                .in("permission_code", REQUIRED_TENANT_PERMISSIONS)));
        if (assignedCount >= REQUIRED_TENANT_PERMISSIONS.size()) {
            return checklistRow("key_permission", "pass", "关键租户权限已分配",
                    "无需处理，后续按角色变更审计");
        }
        return checklistRow("key_permission", "risk", "关键租户权限缺失，可能导致成员无法使用核心模块",
                "核对 tenant_admin、tenant_manager 等角色的成员、客户和商机权限");
    }

    /**
     * 检查附件容量是否接近建议上限，只读取未删除附件大小汇总，不返回文件名或路径。
     */
    private Map<String, Object> capacityCheck(Long tenantId) {
        long usedBytes = attachmentUsedBytes(tenantId);
        if (usedBytes >= ATTACHMENT_QUOTA_WARNING_BYTES) {
            return checklistRow("capacity", "warning", "附件容量已接近或超过内部建议上限",
                    "提醒租户清理无效附件或评估套餐容量");
        }
        return checklistRow("capacity", "pass", "附件容量处于正常范围",
                "无需处理，持续观察容量趋势");
    }

    /**
     * 检查近期高风险审计数量，只返回数量风险，不暴露审计详情。
     */
    private Map<String, Object> abnormalOperationCheck(Long tenantId) {
        AuditLogMapper mapper = auditLogMapper();
        long highRiskCount = mapper == null ? 0L : safeCount(mapper.selectCount(new QueryWrapper<AuditLog>()
                .eq("tenant_id", tenantId)
                .eq("risk_level", "high")
                .ge("created_at", LocalDateTime.now().minusDays(30))));
        if (highRiskCount > 0) {
            return checklistRow("abnormal_operation", "warning", "近30天存在高风险操作记录",
                    "查看平台审计摘要并确认是否需要人工跟进");
        }
        return checklistRow("abnormal_operation", "pass", "未发现近期高风险操作",
                "无需处理，保持审计观察");
    }

    /**
     * 构造标准检查项，字段限定为状态、影响、建议和检查时间。
     */
    private Map<String, Object> checklistRow(String checkCode, String status, String impact, String suggestedAction) {
        return row(
                "checkCode", checkCode,
                "status", status,
                "impact", impact,
                "suggestedAction", suggestedAction,
                "lastCheckedAt", LocalDateTime.now()
        );
    }

    /**
     * 读取租户初始化状态，缺失时由检查项按待处理风险展示。
     */
    private TenantInitializationStatus loadInitializationStatus(Long tenantId) {
        TenantInitializationStatusMapper mapper = initializationStatusMapper();
        if (mapper == null) {
            return null;
        }
        return mapper.selectOne(new QueryWrapper<TenantInitializationStatus>().eq("tenant_id", tenantId));
    }

    private long countDictionaries(Long tenantId) {
        TenantDictionaryItemMapper mapper = dictionaryMapper();
        return mapper == null ? 0L : safeCount(mapper.selectCount(new QueryWrapper<TenantDictionaryItem>()
                .eq("tenant_id", tenantId).eq("enabled", true)));
    }

    private long countStages(Long tenantId) {
        TenantStageConfigMapper mapper = stageMapper();
        return mapper == null ? 0L : safeCount(mapper.selectCount(new QueryWrapper<TenantStageConfig>()
                .eq("tenant_id", tenantId).eq("enabled", true)));
    }

    private long countNumberingRules(Long tenantId) {
        TenantNumberingRuleMapper mapper = numberingRuleMapper();
        return mapper == null ? 0L : safeCount(mapper.selectCount(new QueryWrapper<TenantNumberingRule>()
                .eq("tenant_id", tenantId).eq("enabled", true)));
    }

    private long countBusinessRules(Long tenantId) {
        TenantBusinessConfigMapper mapper = businessConfigMapper();
        return mapper == null ? 0L : safeCount(mapper.selectCount(new QueryWrapper<TenantBusinessConfig>()
                .eq("tenant_id", tenantId)
                .eq("config_category", "business_rule")
                .eq("enabled", true)));
    }

    private long countReportViews(Long tenantId) {
        ReportViewMapper mapper = reportViewMapper();
        return mapper == null ? 0L : safeCount(mapper.selectCount(new QueryWrapper<ReportView>()
                .eq("tenant_id", tenantId)
                .eq("shared", true)));
    }

    /**
     * 统计启用的管理员成员，用于判断关键运营账号是否已经分配。
     */
    private long countTenantAdministrators(Long tenantId) {
        TenantMemberMapper mapper = tenantMemberMapper();
        if (mapper == null) {
            return 0L;
        }
        return safeCount(mapper.selectCount(new QueryWrapper<TenantMember>()
                .eq("tenant_id", tenantId)
                .eq("status", "active")
                .in("role_code", Arrays.asList("owner", "tenant_admin"))));
    }

    /**
     * 查询租户最近成功登录，检查项只关心是否登录过，不返回账号、IP 或设备信息。
     */
    private LoginLog latestTenantLogin(Long tenantId) {
        LoginLogMapper mapper = loginLogMapper();
        if (mapper == null) {
            return null;
        }
        return mapper.selectOne(new QueryWrapper<LoginLog>()
                .eq("tenant_id", tenantId)
                .eq("login_result", "success")
                .orderByDesc("created_at")
                .last("limit 1"));
    }

    /**
     * 汇总未删除附件容量，容量检查只使用大小总和。
     */
    private long attachmentUsedBytes(Long tenantId) {
        AttachmentMapper mapper = attachmentMapper();
        if (mapper == null) {
            return 0L;
        }
        List<Attachment> attachments = mapper.selectList(new QueryWrapper<Attachment>()
                .eq("tenant_id", tenantId)
                .and(wrapper -> wrapper.eq("deleted", false).or().isNull("deleted")));
        long total = 0L;
        if (attachments != null) {
            for (Attachment attachment : attachments) {
                total += attachment == null || attachment.getFileSize() == null ? 0L : attachment.getFileSize();
            }
        }
        return total;
    }

    /**
     * 校验调用者必须来自平台后台，并具备平台租户管理权限。
     */
    private void requirePlatformTenantManagePermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("当前角色无权访问平台租户运维检查清单");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), "platform.tenant.manage");
    }

    /**
     * 查询并校验目标租户存在，检查清单必须绑定真实租户。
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

    private TenantMapper requireTenantMapper() {
        TenantMapper mapper = tenantMapperProvider == null ? null : tenantMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户组件不可用");
        }
        return mapper;
    }

    private TenantInitializationStatusMapper initializationStatusMapper() {
        return initializationStatusMapperProvider == null ? null : initializationStatusMapperProvider.getIfAvailable();
    }

    private TenantDictionaryItemMapper dictionaryMapper() {
        return dictionaryMapperProvider == null ? null : dictionaryMapperProvider.getIfAvailable();
    }

    private TenantStageConfigMapper stageMapper() {
        return stageMapperProvider == null ? null : stageMapperProvider.getIfAvailable();
    }

    private TenantNumberingRuleMapper numberingRuleMapper() {
        return numberingRuleMapperProvider == null ? null : numberingRuleMapperProvider.getIfAvailable();
    }

    private TenantBusinessConfigMapper businessConfigMapper() {
        return businessConfigMapperProvider == null ? null : businessConfigMapperProvider.getIfAvailable();
    }

    private ReportViewMapper reportViewMapper() {
        return reportViewMapperProvider == null ? null : reportViewMapperProvider.getIfAvailable();
    }

    private TenantMemberMapper tenantMemberMapper() {
        return tenantMemberMapperProvider == null ? null : tenantMemberMapperProvider.getIfAvailable();
    }

    private LoginLogMapper loginLogMapper() {
        return loginLogMapperProvider == null ? null : loginLogMapperProvider.getIfAvailable();
    }

    private RolePermissionMapper rolePermissionMapper() {
        return rolePermissionMapperProvider == null ? null : rolePermissionMapperProvider.getIfAvailable();
    }

    private AttachmentMapper attachmentMapper() {
        return attachmentMapperProvider == null ? null : attachmentMapperProvider.getIfAvailable();
    }

    private AuditLogMapper auditLogMapper() {
        return auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
    }

    /**
     * 读取权限范围字符串，空值统一变为空字符串避免空指针影响权限判断。
     */
    private String optionalString(String value) {
        return value == null ? "" : value.trim();
    }

    /**
     * 读取 MyBatis count 结果，空结果按 0 处理。
     */
    private long safeCount(Long value) {
        return value == null ? 0L : value;
    }

    /**
     * 构造保持插入顺序的返回行，便于前端和测试稳定读取字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
