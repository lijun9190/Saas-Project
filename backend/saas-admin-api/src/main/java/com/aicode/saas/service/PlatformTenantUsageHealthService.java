package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.auth.model.LoginLog;
import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.mapper.AutomationExecutionLogMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.module.crm.model.AutomationExecutionLog;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.Ticket;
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
 * 平台租户使用健康度服务，按平台运营口径汇总租户是否真正使用 CRM 核心能力。
 */
@Service
public class PlatformTenantUsageHealthService {
    private static final List<String> REPORT_VIEW_ACTIONS = Arrays.asList(
            "tenant_report.viewed",
            "report.viewed",
            "dashboard.viewed"
    );
    private static final List<String> REPORT_EXPORT_ACTIONS = Arrays.asList(
            "tenant_report.exported",
            "report.exported"
    );

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<LoginLogMapper> loginLogMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<TicketMapper> ticketMapperProvider;
    private final ObjectProvider<AttachmentMapper> attachmentMapperProvider;
    private final ObjectProvider<AutomationExecutionLogMapper> automationExecutionLogMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入平台使用健康度所需数据源，服务只输出聚合统计和运营建议，不暴露租户业务明细。
     */
    @Autowired
    public PlatformTenantUsageHealthService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                            ObjectProvider<LoginLogMapper> loginLogMapperProvider,
                                            ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                            ObjectProvider<CustomerMapper> customerMapperProvider,
                                            ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                            ObjectProvider<ContractMapper> contractMapperProvider,
                                            ObjectProvider<TicketMapper> ticketMapperProvider,
                                            ObjectProvider<AttachmentMapper> attachmentMapperProvider,
                                            ObjectProvider<AutomationExecutionLogMapper> automationExecutionLogMapperProvider,
                                            ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                            RbacPermissionService rbacPermissionService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.loginLogMapperProvider = loginLogMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.contractMapperProvider = contractMapperProvider;
        this.ticketMapperProvider = ticketMapperProvider;
        this.attachmentMapperProvider = attachmentMapperProvider;
        this.automationExecutionLogMapperProvider = automationExecutionLogMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 查询平台租户使用健康度列表，平台侧只读取聚合计数、趋势、健康原因和建议动作。
     */
    public List<Map<String, Object>> usageHealthRows(String actorRoleScope, String actorRoleCode) {
        return usageHealthRows(null, actorRoleScope, actorRoleCode);
    }

    /**
     * 查询平台租户使用健康度列表，并在有操作者时写入脱敏查看审计和趋势记录。
     */
    public List<Map<String, Object>> usageHealthRows(Long actorUserId, String actorRoleScope, String actorRoleCode) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        List<Tenant> tenants = requireTenantMapper().selectList(new QueryWrapper<Tenant>().orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (tenants == null) {
            return rows;
        }
        for (Tenant tenant : tenants) {
            rows.add(usageHealthRow(tenant));
        }
        recordUsageHealthAudit(actorUserId, rows);
        return rows;
    }

    /**
     * 构造单租户使用健康度行，所有字段都是平台可见聚合指标。
     */
    private Map<String, Object> usageHealthRow(Tenant tenant) {
        Long tenantId = tenant.getId();
        LoginLog latestLogin = latestSuccessfulLogin(tenantId);
        long recentLoginCount = countRecentLogins(tenantId);
        long activeMemberCount = countActiveMembers(tenantId);
        long customerCount = countCustomers(tenantId);
        long opportunityCount = countOpportunities(tenantId);
        long contractCount = countContracts(tenantId);
        long ticketCount = countTickets(tenantId);
        AttachmentUsage attachmentUsage = attachmentUsage(tenantId);
        long automationTriggerCount = countAutomationTriggers(tenantId);
        long reportViewCount = countReportActions(tenantId, REPORT_VIEW_ACTIONS);
        long reportExportCount = countReportActions(tenantId, REPORT_EXPORT_ACTIONS);
        UsageHealthAssessment assessment = assessHealth(recentLoginCount, activeMemberCount, customerCount,
                opportunityCount, contractCount, ticketCount, automationTriggerCount, reportViewCount,
                reportExportCount);

        return row(
                "tenantId", tenantId,
                "tenantStatus", tenant.getStatus(),
                "lastLoginAt", latestLogin == null ? null : latestLogin.getCreatedAt(),
                "recentLoginCount", recentLoginCount,
                "activeMemberCount", activeMemberCount,
                "customerCount", customerCount,
                "opportunityCount", opportunityCount,
                "contractCount", contractCount,
                "ticketCount", ticketCount,
                "attachmentCount", attachmentUsage.count,
                "attachmentStorageBytes", attachmentUsage.storageBytes,
                "automationTriggerCount", automationTriggerCount,
                "reportViewCount", reportViewCount,
                "reportExportCount", reportExportCount,
                "recentUsageCount", recentLoginCount + automationTriggerCount + reportViewCount + reportExportCount,
                "activityTrend", assessment.activityTrend,
                "healthLevel", assessment.healthLevel,
                "healthReasons", assessment.healthReasons,
                "suggestedActions", assessment.suggestedActions,
                "usageTrend", row(
                        "recentLoginCount", recentLoginCount,
                        "automationTriggerCount", automationTriggerCount,
                        "reportUsageCount", reportViewCount + reportExportCount,
                        "activityTrend", assessment.activityTrend
                )
        );
    }

    /**
     * 评估租户是否真正使用起来，优先识别无登录、无客户和协作不足这些交付风险。
     */
    private UsageHealthAssessment assessHealth(long recentLoginCount, long activeMemberCount, long customerCount,
                                               long opportunityCount, long contractCount, long ticketCount,
                                               long automationTriggerCount, long reportViewCount,
                                               long reportExportCount) {
        List<String> reasons = new ArrayList<>();
        List<String> actions = new ArrayList<>();
        if (recentLoginCount <= 0) {
            reasons.add("近30天无成功登录");
            actions.add("联系租户管理员完成首次登录和基础数据导入");
        }
        if (activeMemberCount <= 1) {
            reasons.add("活跃成员不足");
            actions.add("协助租户邀请销售、客服或管理成员加入");
        }
        if (customerCount <= 0) {
            reasons.add("未创建客户数据");
            actions.add("引导租户导入客户或创建首批客户资料");
        }
        long crmWorkload = opportunityCount + contractCount + ticketCount;
        if (customerCount > 0 && crmWorkload == 0) {
            reasons.add("客户后续业务对象尚未产生");
            actions.add("跟进商机、合同或工单使用培训");
        }
        long platformUsage = automationTriggerCount + reportViewCount + reportExportCount;
        String healthLevel;
        if (recentLoginCount <= 0 || customerCount <= 0) {
            healthLevel = "high_risk";
        } else if (activeMemberCount <= 1 || crmWorkload == 0 || platformUsage == 0) {
            healthLevel = "attention";
        } else {
            healthLevel = "healthy";
        }
        if (reasons.isEmpty()) {
            reasons.add("登录、客户和协作使用稳定");
            actions.add("保持当前运营节奏");
        }
        String activityTrend = recentLoginCount <= 0 && platformUsage == 0 ? "inactive"
                : recentLoginCount >= 3 && customerCount >= 5 ? "active" : "warming_up";
        return new UsageHealthAssessment(healthLevel, activityTrend, reasons, actions);
    }

    /**
     * 查询最近一次成功登录，用于平台判断租户最近是否仍在使用系统。
     */
    private LoginLog latestSuccessfulLogin(Long tenantId) {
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
     * 统计近 30 天成功登录次数，作为活跃趋势的核心信号。
     */
    private long countRecentLogins(Long tenantId) {
        LoginLogMapper mapper = loginLogMapper();
        if (mapper == null) {
            return 0L;
        }
        return safeCount(mapper.selectCount(new QueryWrapper<LoginLog>()
                .eq("tenant_id", tenantId)
                .eq("login_result", "success")
                .ge("created_at", LocalDateTime.now().minusDays(30))));
    }

    /**
     * 统计启用成员数量，避免仅创建管理员账号但团队未进入系统的租户被误判为健康。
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
     * 统计客户数量，只返回数量，不读取客户名称、联系人或地址等明细。
     */
    private long countCustomers(Long tenantId) {
        CustomerMapper mapper = customerMapper();
        return mapper == null ? 0L : safeCount(mapper.selectCount(new QueryWrapper<Customer>().eq("tenant_id", tenantId)));
    }

    /**
     * 统计商机数量，用于判断销售流程是否开始运转。
     */
    private long countOpportunities(Long tenantId) {
        OpportunityMapper mapper = opportunityMapper();
        return mapper == null ? 0L : safeCount(mapper.selectCount(new QueryWrapper<Opportunity>().eq("tenant_id", tenantId)));
    }

    /**
     * 统计合同数量，只输出数量，不返回合同编号、金额或客户明细。
     */
    private long countContracts(Long tenantId) {
        ContractMapper mapper = contractMapper();
        return mapper == null ? 0L : safeCount(mapper.selectCount(new QueryWrapper<Contract>().eq("tenant_id", tenantId)));
    }

    /**
     * 统计工单数量，用于判断售后协同是否产生真实使用痕迹。
     */
    private long countTickets(Long tenantId) {
        TicketMapper mapper = ticketMapper();
        return mapper == null ? 0L : safeCount(mapper.selectCount(new QueryWrapper<Ticket>().eq("tenant_id", tenantId)));
    }

    /**
     * 统计附件数量和容量，只保留用量指标，不返回文件名、路径或 storageKey。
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
                count++;
                storageBytes += attachment.getFileSize() == null ? 0L : attachment.getFileSize();
            }
        }
        return new AttachmentUsage(count, storageBytes);
    }

    /**
     * 统计自动化执行日志数量，作为租户是否开始使用流程自动化的聚合信号。
     */
    private long countAutomationTriggers(Long tenantId) {
        AutomationExecutionLogMapper mapper = automationExecutionLogMapper();
        if (mapper == null) {
            return 0L;
        }
        return safeCount(mapper.selectCount(new QueryWrapper<AutomationExecutionLog>().eq("tenant_id", tenantId)));
    }

    /**
     * 通过审计动作统计报表查看或导出次数，结果只保留动作数量。
     */
    private long countReportActions(Long tenantId, List<String> actions) {
        AuditLogMapper mapper = auditLogMapper();
        if (mapper == null) {
            return 0L;
        }
        return safeCount(mapper.selectCount(new QueryWrapper<AuditLog>()
                .eq("tenant_id", tenantId)
                .in("action", actions)));
    }

    /**
     * 写入平台查看审计和单租户趋势记录，审计详情只包含聚合指标摘要。
     */
    private void recordUsageHealthAudit(Long actorUserId, List<Map<String, Object>> rows) {
        if (actorUserId == null) {
            return;
        }
        AuditLogMapper mapper = auditLogMapper();
        if (mapper == null) {
            return;
        }
        int highRiskCount = 0;
        for (Map<String, Object> row : rows) {
            if ("high_risk".equals(row.get("healthLevel"))) {
                highRiskCount++;
            }
            recordTenantTrend(mapper, actorUserId, row);
        }
        AuditLog viewLog = new AuditLog(null, null, actorUserId, "tenant.usage_health_viewed",
                "平台查看租户使用健康度，tenantCount=" + rows.size() + "，highRiskCount=" + highRiskCount);
        viewLog.markObject("tenant_usage_health", null, "normal");
        mapper.insert(viewLog);
    }

    /**
     * 记录单租户健康度趋势，并在健康等级降级为高风险时写入高风险审计。
     */
    private void recordTenantTrend(AuditLogMapper mapper, Long actorUserId, Map<String, Object> row) {
        Long tenantId = longValue(row.get("tenantId"));
        String currentHealthLevel = stringValue(row.get("healthLevel"));
        String previousHealthLevel = latestHealthLevel(mapper, tenantId);
        String summary = usageHealthMetricSummary(row, previousHealthLevel);
        AuditLog trendLog = new AuditLog(null, tenantId, actorUserId, "tenant.usage_health_trend_recorded", summary);
        trendLog.markObject("tenant_usage_health", tenantId, "normal");
        mapper.insert(trendLog);
        if ("high_risk".equals(currentHealthLevel) && !"high_risk".equals(previousHealthLevel)) {
            AuditLog riskLog = new AuditLog(null, tenantId, actorUserId, "tenant.usage_health_high_risk",
                    "租户 " + tenantId + " 使用健康度降级为 high_risk，" + summary);
            riskLog.markObject("tenant_usage_health", tenantId, "high");
            mapper.insert(riskLog);
        }
    }

    /**
     * 读取上一条健康度趋势记录中的等级，详情格式由本服务写入并保持简单键值结构。
     */
    private String latestHealthLevel(AuditLogMapper mapper, Long tenantId) {
        if (tenantId == null) {
            return null;
        }
        AuditLog latest = mapper.selectOne(new QueryWrapper<AuditLog>()
                .eq("tenant_id", tenantId)
                .eq("action", "tenant.usage_health_trend_recorded")
                .orderByDesc("created_at")
                .last("limit 1"));
        if (latest == null || latest.getDetail() == null) {
            return null;
        }
        String marker = "healthLevel=";
        int start = latest.getDetail().indexOf(marker);
        if (start < 0) {
            return null;
        }
        int valueStart = start + marker.length();
        int valueEnd = latest.getDetail().indexOf('，', valueStart);
        if (valueEnd < 0) {
            valueEnd = latest.getDetail().length();
        }
        return latest.getDetail().substring(valueStart, valueEnd).trim();
    }

    /**
     * 生成健康度趋势摘要，只记录健康等级和关键聚合指标，不拼接业务明细。
     */
    private String usageHealthMetricSummary(Map<String, Object> row, String previousHealthLevel) {
        return "tenantId=" + row.get("tenantId")
                + "，healthLevel=" + row.get("healthLevel")
                + "，previousHealthLevel=" + (previousHealthLevel == null ? "none" : previousHealthLevel)
                + "，recentLoginCount=" + metricNumber(row.get("recentLoginCount"))
                + "，activeMemberCount=" + metricNumber(row.get("activeMemberCount"))
                + "，customerCount=" + metricNumber(row.get("customerCount"))
                + "，opportunityCount=" + metricNumber(row.get("opportunityCount"))
                + "，contractCount=" + metricNumber(row.get("contractCount"))
                + "，ticketCount=" + metricNumber(row.get("ticketCount"))
                + "，automationTriggerCount=" + metricNumber(row.get("automationTriggerCount"))
                + "，reportViewCount=" + metricNumber(row.get("reportViewCount"))
                + "，reportExportCount=" + metricNumber(row.get("reportExportCount"));
    }

    /**
     * 校验调用者必须来自平台后台，并具备平台租户管理权限。
     */
    private void requirePlatformTenantManagePermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("当前角色无权访问平台租户使用健康度");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), "platform.tenant.manage");
    }

    /**
     * 获取租户 Mapper，租户列表是健康度行的根数据源，缺失时必须暴露装配问题。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper mapper = tenantMapperProvider == null ? null : tenantMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户组件不可用");
        }
        return mapper;
    }

    private LoginLogMapper loginLogMapper() {
        return loginLogMapperProvider == null ? null : loginLogMapperProvider.getIfAvailable();
    }

    private TenantMemberMapper tenantMemberMapper() {
        return tenantMemberMapperProvider == null ? null : tenantMemberMapperProvider.getIfAvailable();
    }

    private CustomerMapper customerMapper() {
        return customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
    }

    private OpportunityMapper opportunityMapper() {
        return opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
    }

    private ContractMapper contractMapper() {
        return contractMapperProvider == null ? null : contractMapperProvider.getIfAvailable();
    }

    private TicketMapper ticketMapper() {
        return ticketMapperProvider == null ? null : ticketMapperProvider.getIfAvailable();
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

    /**
     * 读取权限范围字符串，空值统一变为空字符串避免空指针影响权限错误信息。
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
     * 读取数值型指标，异常值按 0 写入趋势摘要。
     */
    private long metricNumber(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    /**
     * 读取租户编号，无法解析时返回空值并由调用方跳过对比。
     */
    private Long longValue(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value == null) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 将对象转换为字符串，空值返回空字符串。
     */
    private String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    /**
     * 构造保持插入顺序的返回行，便于前端展示和测试稳定读取字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 附件用量聚合结果，只包含数量和容量，不保留文件明细。
     */
    private static class AttachmentUsage {
        private final long count;
        private final long storageBytes;

        private AttachmentUsage(long count, long storageBytes) {
            this.count = count;
            this.storageBytes = storageBytes;
        }
    }

    /**
     * 使用健康度评估结果，封装等级、趋势、原因和处理建议。
     */
    private static class UsageHealthAssessment {
        private final String healthLevel;
        private final String activityTrend;
        private final List<String> healthReasons;
        private final List<String> suggestedActions;

        private UsageHealthAssessment(String healthLevel, String activityTrend,
                                      List<String> healthReasons, List<String> suggestedActions) {
            this.healthLevel = healthLevel;
            this.activityTrend = activityTrend;
            this.healthReasons = healthReasons;
            this.suggestedActions = suggestedActions;
        }
    }
}
