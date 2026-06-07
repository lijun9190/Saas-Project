package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.mapper.AutomationExecutionLogMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.module.crm.model.AutomationExecutionLog;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.tenant.mapper.PlatformOpsEventMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.PlatformOpsEvent;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台容量限额摘要服务，按租户汇总附件容量、成员、客户、导出、自动化和异常事件数量。
 */
@Service
public class PlatformOpsCapacityService {
    private static final List<String> REPORT_EXPORT_ACTIONS = Arrays.asList(
            "tenant_report.exported",
            "report.exported"
    );
    private static final List<String> ACTIVE_EVENT_STATUSES = Arrays.asList("pending", "processing");
    private static final long MEMBER_ATTENTION_THRESHOLD = 100L;
    private static final long MEMBER_ABNORMAL_THRESHOLD = 200L;
    private static final long CUSTOMER_ATTENTION_THRESHOLD = 5000L;
    private static final long CUSTOMER_ABNORMAL_THRESHOLD = 10000L;
    private static final long REPORT_EXPORT_ATTENTION_THRESHOLD = 100L;
    private static final long REPORT_EXPORT_ABNORMAL_THRESHOLD = 500L;
    private static final long AUTOMATION_ATTENTION_THRESHOLD = 1000L;
    private static final long AUTOMATION_ABNORMAL_THRESHOLD = 5000L;
    private static final long OPS_EVENT_ABNORMAL_THRESHOLD = 10L;

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<AttachmentMapper> attachmentMapperProvider;
    private final ObjectProvider<AutomationExecutionLogMapper> automationExecutionLogMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<PlatformOpsEventMapper> opsEventMapperProvider;
    private final StorageProperties storageProperties;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入容量摘要所需聚合数据源，所有读取都只返回平台可见统计指标。
     */
    @Autowired
    public PlatformOpsCapacityService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                      ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                      ObjectProvider<CustomerMapper> customerMapperProvider,
                                      ObjectProvider<AttachmentMapper> attachmentMapperProvider,
                                      ObjectProvider<AutomationExecutionLogMapper> automationExecutionLogMapperProvider,
                                      ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                      ObjectProvider<PlatformOpsEventMapper> opsEventMapperProvider,
                                      StorageProperties storageProperties,
                                      RbacPermissionService rbacPermissionService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.attachmentMapperProvider = attachmentMapperProvider;
        this.automationExecutionLogMapperProvider = automationExecutionLogMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.opsEventMapperProvider = opsEventMapperProvider;
        this.storageProperties = storageProperties;
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 查询平台容量限额摘要，调用者必须来自平台并具备租户管理权限。
     */
    public List<Map<String, Object>> capacityRows(String actorRoleScope, String actorRoleCode) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        List<Tenant> tenants = requireTenantMapper().selectList(new QueryWrapper<Tenant>().orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (tenants == null) {
            return rows;
        }
        for (Tenant tenant : tenants) {
            if (tenant != null) {
                rows.add(capacityRow(tenant));
            }
        }
        return rows;
    }

    /**
     * 构造单租户容量摘要行，只输出数量、等级和建议动作，不暴露租户名称或业务对象明细。
     */
    private Map<String, Object> capacityRow(Tenant tenant) {
        Long tenantId = tenant.getId();
        AttachmentUsage attachmentUsage = attachmentUsage(tenantId);
        long activeMemberCount = countActiveMembers(tenantId);
        long customerCount = countCustomers(tenantId);
        long reportExportCount = countReportExports(tenantId);
        long automationExecutionCount = countAutomationExecutions(tenantId);
        long opsEventCount = countActiveOpsEvents(tenantId);
        long attachmentQuotaBytes = storageProperties == null ? 0L : storageProperties.getTenantQuotaBytes();

        Map<String, Object> metricLevels = new LinkedHashMap<>();
        metricLevels.put("attachmentStorage", attachmentLevel(attachmentUsage.storageBytes, attachmentQuotaBytes));
        metricLevels.put("activeMember", thresholdLevel(activeMemberCount, MEMBER_ATTENTION_THRESHOLD, MEMBER_ABNORMAL_THRESHOLD));
        metricLevels.put("customer", thresholdLevel(customerCount, CUSTOMER_ATTENTION_THRESHOLD, CUSTOMER_ABNORMAL_THRESHOLD));
        metricLevels.put("reportExport", thresholdLevel(reportExportCount, REPORT_EXPORT_ATTENTION_THRESHOLD, REPORT_EXPORT_ABNORMAL_THRESHOLD));
        metricLevels.put("automationExecution", thresholdLevel(automationExecutionCount, AUTOMATION_ATTENTION_THRESHOLD, AUTOMATION_ABNORMAL_THRESHOLD));
        metricLevels.put("opsEvent", opsEventLevel(opsEventCount));
        List<String> suggestedActions = suggestedActions(metricLevels);

        return row(
                "tenantId", tenantId,
                "tenantStatus", tenant.getStatus(),
                "attachmentCount", attachmentUsage.count,
                "attachmentStorageBytes", attachmentUsage.storageBytes,
                "attachmentQuotaBytes", attachmentQuotaBytes,
                "attachmentUsagePercent", usagePercent(attachmentUsage.storageBytes, attachmentQuotaBytes),
                "activeMemberCount", activeMemberCount,
                "customerCount", customerCount,
                "reportExportCount", reportExportCount,
                "automationExecutionCount", automationExecutionCount,
                "opsEventCount", opsEventCount,
                "capacityLevel", maxLevel(metricLevels),
                "metricLevels", metricLevels,
                "suggestedActions", suggestedActions
        );
    }

    /**
     * 统计附件数量和容量，仅读取附件元数据并过滤软删除记录，不触碰真实文件内容。
     */
    private AttachmentUsage attachmentUsage(Long tenantId) {
        AttachmentMapper mapper = attachmentMapper();
        if (mapper == null) {
            return new AttachmentUsage(0L, 0L);
        }
        List<Attachment> attachments = mapper.selectList(new QueryWrapper<Attachment>()
                .eq("tenant_id", tenantId)
                .and(wrapper -> wrapper.eq("deleted", false).or().isNull("deleted")));
        long count = 0L;
        long storageBytes = 0L;
        if (attachments != null) {
            for (Attachment attachment : attachments) {
                if (attachment != null && tenantId.equals(attachment.getTenantId())
                        && !Boolean.TRUE.equals(attachment.getDeleted())) {
                    count++;
                    storageBytes += attachment.getFileSize() == null ? 0L : attachment.getFileSize();
                }
            }
        }
        return new AttachmentUsage(count, storageBytes);
    }

    /**
     * 统计启用成员数量，只返回成员数量，不读取成员个人资料。
     */
    private long countActiveMembers(Long tenantId) {
        TenantMemberMapper mapper = tenantMemberMapper();
        if (mapper == null) {
            return 0L;
        }
        return safeCount(mapper.selectCount(new QueryWrapper<TenantMember>()
                .eq("tenant_id", tenantId)
                .eq("status", "active")));
    }

    /**
     * 统计客户数量，只读取 count，不返回客户名称、联系人或地址。
     */
    private long countCustomers(Long tenantId) {
        CustomerMapper mapper = customerMapper();
        if (mapper == null) {
            return 0L;
        }
        return safeCount(mapper.selectCount(new QueryWrapper<Customer>().eq("tenant_id", tenantId)));
    }

    /**
     * 统计报表导出次数，只按审计动作聚合，不返回导出范围或文件名。
     */
    private long countReportExports(Long tenantId) {
        AuditLogMapper mapper = auditLogMapper();
        if (mapper == null) {
            return 0L;
        }
        return safeCount(mapper.selectCount(new QueryWrapper<AuditLog>()
                .eq("tenant_id", tenantId)
                .in("action", REPORT_EXPORT_ACTIONS)));
    }

    /**
     * 统计自动化执行次数，只读取执行日志数量，不返回规则名称或对象 ID。
     */
    private long countAutomationExecutions(Long tenantId) {
        AutomationExecutionLogMapper mapper = automationExecutionLogMapper();
        if (mapper == null) {
            return 0L;
        }
        return safeCount(mapper.selectCount(new QueryWrapper<AutomationExecutionLog>().eq("tenant_id", tenantId)));
    }

    /**
     * 统计未关闭异常事件数量，作为平台容量/运营压力的聚合信号。
     */
    private long countActiveOpsEvents(Long tenantId) {
        PlatformOpsEventMapper mapper = opsEventMapper();
        if (mapper == null) {
            return 0L;
        }
        return safeCount(mapper.selectCount(new QueryWrapper<PlatformOpsEvent>()
                .eq("tenant_id", tenantId)
                .in("status", ACTIVE_EVENT_STATUSES)));
    }

    /**
     * 根据附件容量占租户配额比例判断容量等级。
     */
    private String attachmentLevel(long storageBytes, long quotaBytes) {
        if (quotaBytes <= 0) {
            return "normal";
        }
        if (storageBytes > quotaBytes) {
            return "abnormal";
        }
        return storageBytes * 100L >= quotaBytes * 80L ? "attention" : "normal";
    }

    /**
     * 根据固定运营阈值判断计数类容量等级。
     */
    private String thresholdLevel(long value, long attentionThreshold, long abnormalThreshold) {
        if (value >= abnormalThreshold) {
            return "abnormal";
        }
        if (value >= attentionThreshold) {
            return "attention";
        }
        return "normal";
    }

    /**
     * 异常事件只要存在未关闭记录即需要关注，数量较多时标记异常。
     */
    private String opsEventLevel(long value) {
        if (value >= OPS_EVENT_ABNORMAL_THRESHOLD) {
            return "abnormal";
        }
        return value > 0 ? "attention" : "normal";
    }

    /**
     * 按所有指标中的最高风险等级生成容量总等级。
     */
    private String maxLevel(Map<String, Object> metricLevels) {
        if (metricLevels.containsValue("abnormal")) {
            return "abnormal";
        }
        if (metricLevels.containsValue("attention")) {
            return "attention";
        }
        return "normal";
    }

    /**
     * 根据异常指标生成平台侧建议动作，建议只描述运营动作，不包含业务明细。
     */
    private List<String> suggestedActions(Map<String, Object> metricLevels) {
        List<String> actions = new ArrayList<>();
        if (!"normal".equals(metricLevels.get("attachmentStorage"))) {
            actions.add("清理附件容量或扩容租户附件配额");
        }
        if (!"normal".equals(metricLevels.get("activeMember"))) {
            actions.add("核对成员容量是否需要升级套餐或清理停用账号");
        }
        if (!"normal".equals(metricLevels.get("customer"))) {
            actions.add("核对客户容量是否接近套餐上限");
        }
        if (!"normal".equals(metricLevels.get("reportExport"))) {
            actions.add("关注报表导出频率并核对导出治理策略");
        }
        if (!"normal".equals(metricLevels.get("automationExecution"))) {
            actions.add("关注自动化执行规模并核对规则配置");
        }
        if (!"normal".equals(metricLevels.get("opsEvent"))) {
            actions.add("处理未关闭异常事件并跟进原因收敛");
        }
        if (actions.isEmpty()) {
            actions.add("容量与限额处于正常范围");
        }
        return actions;
    }

    /**
     * 计算附件容量使用率，保留一位小数便于平台看板展示。
     */
    private double usagePercent(long usedBytes, long quotaBytes) {
        if (quotaBytes <= 0) {
            return 0D;
        }
        return Math.round((usedBytes * 1000D / quotaBytes)) / 10D;
    }

    /**
     * 校验调用者必须来自平台后台，并具备平台租户管理权限。
     */
    private void requirePlatformTenantManagePermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("当前角色无权访问平台容量摘要");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), "platform.tenant.manage");
    }

    /**
     * 获取租户 Mapper，容量摘要必须以租户列表为根数据源。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper mapper = tenantMapperProvider == null ? null : tenantMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户组件不可用");
        }
        return mapper;
    }

    private TenantMemberMapper tenantMemberMapper() {
        return tenantMemberMapperProvider == null ? null : tenantMemberMapperProvider.getIfAvailable();
    }

    private CustomerMapper customerMapper() {
        return customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
    }

    private AttachmentMapper attachmentMapper() {
        return attachmentMapperProvider == null ? null : attachmentMapperProvider.getIfAvailable();
    }

    private AutomationExecutionLogMapper automationExecutionLogMapper() {
        return automationExecutionLogMapperProvider == null ? null : automationExecutionLogMapperProvider.getIfAvailable();
    }

    private AuditLogMapper auditLogMapper() {
        return auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
    }

    private PlatformOpsEventMapper opsEventMapper() {
        return opsEventMapperProvider == null ? null : opsEventMapperProvider.getIfAvailable();
    }

    /**
     * 读取 MyBatis count 结果，空值按 0 处理。
     */
    private long safeCount(Long value) {
        return value == null ? 0L : value;
    }

    /**
     * 读取权限范围字符串，空值统一变为空字符串避免空指针影响权限错误信息。
     */
    private String optionalString(String value) {
        return value == null ? "" : value.trim();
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

    /**
     * 附件容量聚合结果，只保留数量和字节数。
     */
    private static class AttachmentUsage {
        private final long count;
        private final long storageBytes;

        private AttachmentUsage(long count, long storageBytes) {
            this.count = count;
            this.storageBytes = storageBytes;
        }
    }
}
