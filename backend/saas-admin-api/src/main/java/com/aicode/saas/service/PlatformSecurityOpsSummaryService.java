package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.auth.model.LoginLog;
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
import java.util.Locale;
import java.util.Map;

/**
 * 平台安全运营摘要服务，汇总登录、越权、导出、配置和平台管理员操作的只读风险信号。
 */
@Service
public class PlatformSecurityOpsSummaryService {
    private static final String MODULE_HIGH_RISK_LOGIN = "high_risk_login";
    private static final String MODULE_ACCESS_DENIED = "access_denied";
    private static final String MODULE_SENSITIVE_EXPORT = "sensitive_export";
    private static final String MODULE_CONFIG_CHANGE = "config_change";
    private static final String MODULE_PLATFORM_ADMIN = "platform_admin";
    private static final List<String> MODULES = Arrays.asList(
            MODULE_HIGH_RISK_LOGIN,
            MODULE_ACCESS_DENIED,
            MODULE_SENSITIVE_EXPORT,
            MODULE_CONFIG_CHANGE,
            MODULE_PLATFORM_ADMIN
    );
    private static final List<String> RISK_LEVELS = Arrays.asList("high", "medium", "normal");

    private final ObjectProvider<LoginLogMapper> loginLogMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入安全运营摘要依赖，Mapper 缺失时对应数据源只返回空聚合。
     */
    @Autowired
    public PlatformSecurityOpsSummaryService(ObjectProvider<LoginLogMapper> loginLogMapperProvider,
                                             ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                             RbacPermissionService rbacPermissionService) {
        this.loginLogMapperProvider = loginLogMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 查询平台安全运营摘要，调用方必须来自平台并具备审计查看权限。
     */
    public List<Map<String, Object>> securityOpsRows(String actorRoleScope, String actorRoleCode,
                                                     Long tenantId, String module, String riskLevel,
                                                     LocalDateTime from, LocalDateTime to) {
        requirePlatformAuditPermission(actorRoleScope, actorRoleCode);
        String normalizedModule = normalizeModule(module);
        String normalizedRiskLevel = normalizeRiskLevel(riskLevel);
        Map<String, SummaryBucket> buckets = new LinkedHashMap<>();
        if (moduleMatches(normalizedModule, MODULE_HIGH_RISK_LOGIN)) {
            collectLoginRisks(buckets, tenantId, normalizedRiskLevel, from, to);
        }
        if (requiresAuditRows(normalizedModule)) {
            collectAuditRisks(buckets, tenantId, normalizedModule, normalizedRiskLevel, from, to);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (SummaryBucket bucket : buckets.values()) {
            rows.add(bucket.toRow());
        }
        rows.sort(this::compareRow);
        return rows;
    }

    /**
     * 聚合登录失败风险，只使用结构化字段计算次数和最近时间，不返回账号、IP、UA 或失败原因。
     */
    private void collectLoginRisks(Map<String, SummaryBucket> buckets, Long tenantId, String riskLevel,
                                   LocalDateTime from, LocalDateTime to) {
        LoginLogMapper mapper = loginLogMapper();
        if (mapper == null) {
            return;
        }
        List<LoginLog> logs = mapper.selectList(loginQuery(tenantId, from, to));
        if (logs == null || logs.isEmpty()) {
            return;
        }
        LoginFailureFrequency frequency = LoginFailureFrequency.from(logs);
        for (LoginLog log : logs) {
            if (log == null || !tenantMatches(tenantId, log.getTenantId())) {
                continue;
            }
            String rowRiskLevel = loginRiskLevel(log, frequency);
            if (!riskMatches(riskLevel, rowRiskLevel)) {
                continue;
            }
            addEvent(buckets, MODULE_HIGH_RISK_LOGIN, log.getTenantId(), rowRiskLevel, log.getCreatedAt());
        }
    }

    /**
     * 构造登录风险查询条件，登录日志没有风险列，因此风险筛选在内存聚合阶段完成。
     */
    private QueryWrapper<LoginLog> loginQuery(Long tenantId, LocalDateTime from, LocalDateTime to) {
        QueryWrapper<LoginLog> query = new QueryWrapper<LoginLog>()
                .eq("login_result", "failed")
                .orderByDesc("created_at")
                .last("limit 500");
        applyTenantAndTimeFilters(query, tenantId, from, to);
        return query;
    }

    /**
     * 聚合审计日志风险，分类后只保留模块、租户、风险等级、数量和最近时间。
     */
    private void collectAuditRisks(Map<String, SummaryBucket> buckets, Long tenantId, String module, String riskLevel,
                                   LocalDateTime from, LocalDateTime to) {
        AuditLogMapper mapper = auditLogMapper();
        if (mapper == null) {
            return;
        }
        List<AuditLog> logs = mapper.selectList(auditQuery(tenantId, module, riskLevel, from, to));
        if (logs == null || logs.isEmpty()) {
            return;
        }
        for (AuditLog log : logs) {
            if (log == null || !tenantMatches(tenantId, log.getTenantId())) {
                continue;
            }
            String rowModule = classifyAuditModule(log);
            if (rowModule == null || !moduleMatches(module, rowModule)) {
                continue;
            }
            String rowRiskLevel = auditRiskLevel(log, rowModule);
            if (!riskMatches(riskLevel, rowRiskLevel)) {
                continue;
            }
            addEvent(buckets, rowModule, log.getTenantId(), rowRiskLevel, log.getCreatedAt());
        }
    }

    /**
     * 构造审计日志查询条件，按模块收窄动作范围并支持租户、风险和时间筛选。
     */
    private QueryWrapper<AuditLog> auditQuery(Long tenantId, String module, String riskLevel,
                                              LocalDateTime from, LocalDateTime to) {
        QueryWrapper<AuditLog> query = new QueryWrapper<AuditLog>()
                .orderByDesc("created_at")
                .last("limit 500");
        applyTenantAndTimeFilters(query, tenantId, from, to);
        if (riskLevel != null) {
            query.eq("risk_level", riskLevel);
        }
        applyAuditModuleFilter(query, module);
        return query;
    }

    /**
     * 为审计查询追加模块动作条件，避免平台摘要扫描无关业务审计。
     */
    private void applyAuditModuleFilter(QueryWrapper<AuditLog> query, String module) {
        if (MODULE_ACCESS_DENIED.equals(module)) {
            query.and(wrapper -> wrapper.like("action", "permission.denied")
                    .or().like("action", "permission_denied")
                    .or().like("action", "access_denied")
                    .or().like("action", "unauthorized")
                    .or().like("action", "forbidden"));
            return;
        }
        if (MODULE_SENSITIVE_EXPORT.equals(module)) {
            query.like("action", "export");
            return;
        }
        if (MODULE_CONFIG_CHANGE.equals(module)) {
            query.and(wrapper -> wrapper.like("action", "config").or().like("object_type", "config"));
            return;
        }
        if (MODULE_PLATFORM_ADMIN.equals(module)) {
            query.isNull("tenant_id").likeRight("action", "platform.");
            return;
        }
        query.and(wrapper -> wrapper.like("action", "permission.denied")
                .or().like("action", "permission_denied")
                .or().like("action", "access_denied")
                .or().like("action", "unauthorized")
                .or().like("action", "forbidden")
                .or().like("action", "export")
                .or().like("action", "config")
                .or().like("object_type", "config")
                .or().likeRight("action", "platform."));
    }

    /**
     * 登录风险按未知账号和同源失败频率分级，避免在摘要响应中暴露具体来源。
     */
    private String loginRiskLevel(LoginLog log, LoginFailureFrequency frequency) {
        if (!"failed".equals(defaultString(log.getLoginResult()))) {
            return "normal";
        }
        if ("unknown".equals(defaultString(log.getUserType()))
                || frequency.ipFailureCount(log.getIpAddress()) >= 3
                || frequency.accountFailureCount(log.getLoginAccount()) >= 3
                || frequency.deviceFailureCount(log.getDeviceFingerprint()) >= 3) {
            return "high";
        }
        return "medium";
    }

    /**
     * 审计风险按已有风险等级和模块底线取高值，配置变更默认高风险，权限拒绝至少中风险。
     */
    private String auditRiskLevel(AuditLog log, String module) {
        String existingRisk = normalizePersistedRiskLevel(log.getRiskLevel());
        String floorRisk = moduleFloorRiskLevel(module);
        return higherRisk(existingRisk, floorRisk);
    }

    /**
     * 分类审计动作，平台管理员操作优先独立归类，避免平台导出动作混入租户敏感导出。
     */
    private String classifyAuditModule(AuditLog log) {
        String action = defaultString(log.getAction()).toLowerCase(Locale.ROOT);
        String objectType = defaultString(log.getObjectType()).toLowerCase(Locale.ROOT);
        if (log.getTenantId() == null && action.startsWith("platform.")) {
            return MODULE_PLATFORM_ADMIN;
        }
        if (action.contains("permission.denied")
                || action.contains("permission_denied")
                || action.contains("access_denied")
                || action.contains("unauthorized")
                || action.contains("forbidden")) {
            return MODULE_ACCESS_DENIED;
        }
        if (action.contains("export")) {
            return MODULE_SENSITIVE_EXPORT;
        }
        if (action.contains("config") || objectType.contains("config")) {
            return MODULE_CONFIG_CHANGE;
        }
        return null;
    }

    /**
     * 向聚合桶追加一次事件，只累加数量和最近时间，不保存任何明细字段。
     */
    private void addEvent(Map<String, SummaryBucket> buckets, String module, Long tenantId, String riskLevel,
                          LocalDateTime occurredAt) {
        String key = module + "|" + (tenantId == null ? "platform" : tenantId) + "|" + riskLevel;
        SummaryBucket bucket = buckets.get(key);
        if (bucket == null) {
            bucket = new SummaryBucket(module, tenantId, riskLevel);
            buckets.put(key, bucket);
        }
        bucket.add(occurredAt);
    }

    /**
     * 登录和审计查询复用的租户与时间窗口过滤条件。
     */
    private <T> void applyTenantAndTimeFilters(QueryWrapper<T> query, Long tenantId,
                                               LocalDateTime from, LocalDateTime to) {
        if (tenantId != null) {
            query.eq("tenant_id", tenantId);
        }
        if (from != null) {
            query.ge("created_at", from);
        }
        if (to != null) {
            query.le("created_at", to);
        }
    }

    /**
     * 判断当前请求是否需要读取审计日志数据源。
     */
    private boolean requiresAuditRows(String module) {
        return module == null || !MODULE_HIGH_RISK_LOGIN.equals(module);
    }

    /**
     * 判断模块筛选是否命中指定模块，空筛选代表全部模块。
     */
    private boolean moduleMatches(String requestedModule, String currentModule) {
        return requestedModule == null || requestedModule.equals(currentModule);
    }

    /**
     * 判断风险筛选是否命中指定风险等级，空筛选代表全部等级。
     */
    private boolean riskMatches(String requestedRiskLevel, String currentRiskLevel) {
        return requestedRiskLevel == null || requestedRiskLevel.equals(currentRiskLevel);
    }

    /**
     * 判断租户筛选是否命中指定租户，平台级审计在租户筛选下不返回。
     */
    private boolean tenantMatches(Long requestedTenantId, Long currentTenantId) {
        return requestedTenantId == null || requestedTenantId.equals(currentTenantId);
    }

    /**
     * 规范化模块筛选编码，避免自由文本进入查询分支。
     */
    private String normalizeModule(String module) {
        String value = optionalString(module);
        if (value == null) {
            return null;
        }
        if (!MODULES.contains(value)) {
            throw new IllegalArgumentException("安全运营模块不支持");
        }
        return value;
    }

    /**
     * 规范化请求风险等级，低风险在安全运营摘要中统一归入 normal。
     */
    private String normalizeRiskLevel(String riskLevel) {
        String value = optionalString(riskLevel);
        if (value == null) {
            return null;
        }
        String normalized = "low".equals(value) ? "normal" : value;
        if (!RISK_LEVELS.contains(normalized)) {
            throw new IllegalArgumentException("安全运营风险级别不支持");
        }
        return normalized;
    }

    /**
     * 规范化持久化风险等级，历史空值或 low 统一视为 normal。
     */
    private String normalizePersistedRiskLevel(String riskLevel) {
        String value = optionalString(riskLevel);
        if ("high".equals(value) || "medium".equals(value)) {
            return value;
        }
        return "normal";
    }

    /**
     * 读取模块风险底线，配置变更和权限拒绝需要优先关注，导出沿用审计写入时的风险等级。
     */
    private String moduleFloorRiskLevel(String module) {
        if (MODULE_CONFIG_CHANGE.equals(module)) {
            return "high";
        }
        if (MODULE_ACCESS_DENIED.equals(module)) {
            return "medium";
        }
        return "normal";
    }

    /**
     * 取两个风险等级中的较高等级，顺序为 high、medium、normal。
     */
    private String higherRisk(String first, String second) {
        return riskRank(first) <= riskRank(second) ? first : second;
    }

    /**
     * 风险排序值越小优先级越高，便于比较两个风险等级。
     */
    private int riskRank(String riskLevel) {
        if ("high".equals(riskLevel)) {
            return 0;
        }
        if ("medium".equals(riskLevel)) {
            return 1;
        }
        return 2;
    }

    /**
     * 校验调用方必须来自平台后台，并具备平台审计查看权限。
     */
    private void requirePlatformAuditPermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("当前角色无权访问平台安全运营摘要");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), "platform.audit.view");
    }

    private LoginLogMapper loginLogMapper() {
        return loginLogMapperProvider == null ? null : loginLogMapperProvider.getIfAvailable();
    }

    private AuditLogMapper auditLogMapper() {
        return auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
    }

    /**
     * 按模块、租户和风险等级稳定排序，便于接口调用方做增量比对。
     */
    private int compareRow(Map<String, Object> first, Map<String, Object> second) {
        int moduleCompare = Integer.compare(moduleOrder(first.get("module")), moduleOrder(second.get("module")));
        if (moduleCompare != 0) {
            return moduleCompare;
        }
        int tenantCompare = Long.compare(tenantOrder(first.get("tenantId")), tenantOrder(second.get("tenantId")));
        if (tenantCompare != 0) {
            return tenantCompare;
        }
        return Integer.compare(riskRank(String.valueOf(first.get("riskLevel"))),
                riskRank(String.valueOf(second.get("riskLevel"))));
    }

    /**
     * 返回模块在摘要中的展示顺序。
     */
    private int moduleOrder(Object module) {
        int index = MODULES.indexOf(String.valueOf(module));
        return index < 0 ? MODULES.size() : index;
    }

    /**
     * 空租户代表平台级审计，排序时放在所有租户后面。
     */
    private long tenantOrder(Object tenantId) {
        if (tenantId == null) {
            return Long.MAX_VALUE;
        }
        if (tenantId instanceof Number) {
            return ((Number) tenantId).longValue();
        }
        try {
            return Long.parseLong(String.valueOf(tenantId));
        } catch (NumberFormatException ex) {
            return Long.MAX_VALUE;
        }
    }

    /**
     * 读取可选字符串参数，空白字符串统一视为未传。
     */
    private String optionalString(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim().toLowerCase(Locale.ROOT);
        return text.isEmpty() ? null : text;
    }

    /**
     * 返回非空字符串，便于审计动作和登录状态做大小写归一化。
     */
    private String defaultString(String value) {
        return value == null ? "" : value.trim();
    }

    /**
     * 单个安全运营聚合桶，只保存聚合字段，避免明细字段进入响应。
     */
    private static class SummaryBucket {
        private final String module;
        private final Long tenantId;
        private final String riskLevel;
        private long count;
        private LocalDateTime latestAt;

        /**
         * 初始化按模块、租户和风险等级分组的聚合桶。
         */
        private SummaryBucket(String module, Long tenantId, String riskLevel) {
            this.module = module;
            this.tenantId = tenantId;
            this.riskLevel = riskLevel;
        }

        /**
         * 累加事件次数，并记录最近一次发生时间。
         */
        private void add(LocalDateTime occurredAt) {
            count++;
            if (occurredAt != null && (latestAt == null || occurredAt.isAfter(latestAt))) {
                latestAt = occurredAt;
            }
        }

        /**
         * 转换为接口返回行，只包含聚合结果、趋势和建议动作。
         */
        private Map<String, Object> toRow() {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("module", module);
            row.put("moduleLabel", moduleLabel(module));
            row.put("tenantId", tenantId);
            row.put("riskLevel", riskLevel);
            row.put("riskLabel", riskLabel(riskLevel));
            row.put("eventCount", count);
            row.put("latestAt", latestAt == null ? null : latestAt.toString());
            row.put("trend", trend(count));
            row.put("suggestedAction", suggestedAction(module, riskLevel));
            return row;
        }

        /**
         * 根据事件数量给出粗粒度趋势，第一版不做外部告警和复杂时间序列分析。
         */
        private String trend(long count) {
            return count >= 3 ? "increasing" : "active";
        }

        /**
         * 返回模块中文标签，便于只读 API 直接展示。
         */
        private String moduleLabel(String module) {
            if (MODULE_HIGH_RISK_LOGIN.equals(module)) {
                return "高风险登录";
            }
            if (MODULE_ACCESS_DENIED.equals(module)) {
                return "越权访问失败";
            }
            if (MODULE_SENSITIVE_EXPORT.equals(module)) {
                return "敏感导出";
            }
            if (MODULE_CONFIG_CHANGE.equals(module)) {
                return "配置高风险变更";
            }
            return "平台管理员操作";
        }

        /**
         * 返回风险等级中文标签，避免前端重复维护映射。
         */
        private String riskLabel(String riskLevel) {
            if ("high".equals(riskLevel)) {
                return "高风险";
            }
            if ("medium".equals(riskLevel)) {
                return "中风险";
            }
            return "正常";
        }

        /**
         * 根据模块和风险等级生成运营建议，只描述处置方向，不包含事件明细。
         */
        private String suggestedAction(String module, String riskLevel) {
            if (MODULE_HIGH_RISK_LOGIN.equals(module)) {
                return "核对登录失败频率并按需调整账号安全策略";
            }
            if (MODULE_ACCESS_DENIED.equals(module)) {
                return "核对角色权限配置和越权访问来源";
            }
            if (MODULE_SENSITIVE_EXPORT.equals(module)) {
                return "复核导出权限、脱敏字段和导出频率";
            }
            if (MODULE_CONFIG_CHANGE.equals(module)) {
                return "复核配置变更记录并确认影响范围";
            }
            return "持续审计平台管理员关键操作";
        }
    }

    /**
     * 登录失败频率统计结果，只保存聚合计数，不保存可识别来源明细。
     */
    private static class LoginFailureFrequency {
        private final Map<String, Integer> ipCounts;
        private final Map<String, Integer> accountCounts;
        private final Map<String, Integer> deviceCounts;

        /**
         * 保存观察窗口内的失败次数索引，供单条登录日志计算风险等级。
         */
        private LoginFailureFrequency(Map<String, Integer> ipCounts, Map<String, Integer> accountCounts,
                                      Map<String, Integer> deviceCounts) {
            this.ipCounts = ipCounts;
            this.accountCounts = accountCounts;
            this.deviceCounts = deviceCounts;
        }

        /**
         * 根据登录日志构建失败频率统计，只使用内存临时键，不进入返回结构。
         */
        private static LoginFailureFrequency from(List<LoginLog> logs) {
            Map<String, Integer> ipCounts = new LinkedHashMap<>();
            Map<String, Integer> accountCounts = new LinkedHashMap<>();
            Map<String, Integer> deviceCounts = new LinkedHashMap<>();
            if (logs != null) {
                for (LoginLog log : logs) {
                    if (log == null || !"failed".equals(log.getLoginResult())) {
                        continue;
                    }
                    increment(ipCounts, log.getIpAddress());
                    increment(accountCounts, log.getLoginAccount());
                    increment(deviceCounts, log.getDeviceFingerprint());
                }
            }
            return new LoginFailureFrequency(ipCounts, accountCounts, deviceCounts);
        }

        /**
         * 返回指定 IP 的失败次数，空值按 0 处理。
         */
        private int ipFailureCount(String ipAddress) {
            return ipCounts.getOrDefault(normalizedKey(ipAddress), 0);
        }

        /**
         * 返回指定脱敏账号的失败次数，空值按 0 处理。
         */
        private int accountFailureCount(String account) {
            return accountCounts.getOrDefault(normalizedKey(account), 0);
        }

        /**
         * 返回指定设备短指纹的失败次数，空值按 0 处理。
         */
        private int deviceFailureCount(String deviceFingerprint) {
            return deviceCounts.getOrDefault(normalizedKey(deviceFingerprint), 0);
        }

        /**
         * 累加非空统计键，空白来源不会进入频率索引。
         */
        private static void increment(Map<String, Integer> counts, String value) {
            String key = normalizedKey(value);
            if (key != null) {
                counts.put(key, counts.getOrDefault(key, 0) + 1);
            }
        }

        /**
         * 规范化临时统计键，空白字段不参与高频判断。
         */
        private static String normalizedKey(String value) {
            if (value == null || value.trim().isEmpty()) {
                return null;
            }
            return value.trim();
        }
    }
}
