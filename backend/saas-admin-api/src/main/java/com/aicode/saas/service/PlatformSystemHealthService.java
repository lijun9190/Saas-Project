package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.AutomationExecutionLogMapper;
import com.aicode.saas.module.crm.mapper.TenantInitializationStatusMapper;
import com.aicode.saas.module.crm.model.AutomationExecutionLog;
import com.aicode.saas.module.crm.model.TenantInitializationStatus;
import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.support.PlatformAuditWriter;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 平台系统健康检查服务，聚合基础依赖和后台任务的只读脱敏状态。
 */
@Service
public class PlatformSystemHealthService {
    private static final String LEVEL_NORMAL = "正常";
    private static final String LEVEL_ATTENTION = "关注";
    private static final String LEVEL_ABNORMAL = "异常";
    private static final int ERROR_SUMMARY_LIMIT = 160;
    private static final Pattern JDBC_URL_PATTERN = Pattern.compile("jdbc:[^\\s，,;]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern SQL_DETAIL_PATTERN = Pattern.compile(
            "\\b(select|insert|update|delete|drop|truncate)\\b\\s+[^\\r\\n;]+",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SENSITIVE_PAIR_PATTERN = Pattern.compile(
            "(password|passwd|pwd|token|secret|api[_-]?key|private[_-]?key)\\s*[=:]\\s*[^\\s&，,;]+",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern WINDOWS_PATH_PATTERN = Pattern.compile("[A-Za-z]:\\\\[^\\s，,;]+");
    private static final long LOW_STORAGE_SPACE_BYTES = 1024L * 1024L * 1024L;

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<AutomationExecutionLogMapper> automationExecutionLogMapperProvider;
    private final ObjectProvider<TenantInitializationStatusMapper> tenantInitializationStatusMapperProvider;
    private final StorageProperties storageProperties;
    private final TenantReportExportAuditService tenantReportExportAuditService;
    private final PlatformAuditWriter platformAuditWriter;

    /**
     * 注入健康检查依赖，所有检查只读取聚合状态并对异常摘要做脱敏处理。
     */
    public PlatformSystemHealthService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                       ObjectProvider<AutomationExecutionLogMapper> automationExecutionLogMapperProvider,
                                       ObjectProvider<TenantInitializationStatusMapper> tenantInitializationStatusMapperProvider,
                                       StorageProperties storageProperties,
                                       TenantReportExportAuditService tenantReportExportAuditService) {
        this(tenantMapperProvider, automationExecutionLogMapperProvider, tenantInitializationStatusMapperProvider,
                storageProperties, tenantReportExportAuditService, null);
    }

    /**
     * 注入健康检查和平台审计依赖，查看健康摘要时只写入模块等级和查看人。
     */
    @Autowired
    public PlatformSystemHealthService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                       ObjectProvider<AutomationExecutionLogMapper> automationExecutionLogMapperProvider,
                                       ObjectProvider<TenantInitializationStatusMapper> tenantInitializationStatusMapperProvider,
                                       StorageProperties storageProperties,
                                       TenantReportExportAuditService tenantReportExportAuditService,
                                       ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.automationExecutionLogMapperProvider = automationExecutionLogMapperProvider;
        this.tenantInitializationStatusMapperProvider = tenantInitializationStatusMapperProvider;
        this.storageProperties = storageProperties;
        this.tenantReportExportAuditService = tenantReportExportAuditService;
        this.platformAuditWriter = auditLogMapperProvider == null ? null : new PlatformAuditWriter(auditLogMapperProvider);
    }

    /**
     * 生成平台系统健康摘要，响应只包含模块、等级、摘要、时间和建议动作。
     */
    public Map<String, Object> systemHealth() {
        List<Map<String, Object>> items = new ArrayList<>();
        items.add(databaseHealth());
        items.add(localStorageHealth());
        items.add(automationExecutorHealth());
        items.add(reportExportHealth());
        items.add(tenantInitializationHealth());
        return row(
                "overallLevel", overallLevel(items),
                "checkedAt", LocalDateTime.now().toString(),
                "items", items
        );
    }

    /**
     * 生成平台系统健康摘要并写入查看审计，审计只保留查看人、整体等级和模块等级。
     */
    public Map<String, Object> systemHealth(Long actorUserId) {
        Map<String, Object> health = systemHealth();
        writeHealthViewedAudit(actorUserId, health);
        return health;
    }

    /**
     * 执行数据库只读探活，只验证连接可用性，不返回连接串、SQL 或业务数据。
     */
    private Map<String, Object> databaseHealth() {
        TenantMapper tenantMapper = tenantMapperProvider == null ? null : tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            return item("database", LEVEL_ATTENTION, "数据库探活组件不可用", null,
                    "检查平台数据库 Mapper 装配状态");
        }
        try {
            tenantMapper.selectCount(new QueryWrapper<Tenant>().last("LIMIT 1"));
            return item("database", LEVEL_NORMAL, "数据库连接正常", null,
                    "无需处理");
        } catch (RuntimeException ex) {
            return item("database", LEVEL_ABNORMAL, "数据库连接异常", null,
                    "查看应用日志和数据库服务状态", "errorSummary", sanitizeErrorSummary(ex));
        }
    }

    /**
     * 检查本地存储根目录配置、可访问性和剩余空间摘要，不返回真实路径或文件名。
     */
    private Map<String, Object> localStorageHealth() {
        if (storageProperties == null || blank(storageProperties.getRootPath())) {
            return item("local_storage", LEVEL_ATTENTION, "本地文件存储根目录未配置", null,
                    "配置受控的本地文件存储根目录");
        }
        if (!"local".equalsIgnoreCase(defaultString(storageProperties.getProvider()))) {
            return item("local_storage", LEVEL_ATTENTION, "当前文件存储不是本地模式", null,
                    "确认平台健康检查接入当前存储 provider");
        }
        try {
            Path root = Paths.get(storageProperties.getRootPath()).toAbsolutePath().normalize();
            if (!Files.exists(root)) {
                return item("local_storage", LEVEL_ATTENTION, "本地文件存储根目录不存在", null,
                        "创建受控存储根目录并确认服务账号可访问");
            }
            if (!Files.isDirectory(root) || !Files.isReadable(root)) {
                return item("local_storage", LEVEL_ABNORMAL, "本地文件存储根目录不可访问", null,
                        "检查目录权限和挂载状态");
            }
            FileStore fileStore = Files.getFileStore(root);
            long usableSpace = fileStore.getUsableSpace();
            String level = usableSpace < LOW_STORAGE_SPACE_BYTES ? LEVEL_ATTENTION : LEVEL_NORMAL;
            String action = LEVEL_NORMAL.equals(level) ? "无需处理" : "清理空间或扩容本地存储";
            return item("local_storage", level, "本地文件存储根目录可访问", null, action,
                    "spaceSummary", "剩余空间约 " + humanSize(usableSpace));
        } catch (RuntimeException | IOException ex) {
            return item("local_storage", LEVEL_ABNORMAL, "本地文件存储根目录检查失败", null,
                    "检查目录权限、挂载状态和应用运行账号", "errorSummary", sanitizeErrorSummary(ex));
        }
    }

    /**
     * 聚合最近一次自动化执行状态，只返回执行结果等级和最近时间，不返回规则配置或对象明细。
     */
    private Map<String, Object> automationExecutorHealth() {
        AutomationExecutionLogMapper mapper = automationExecutionLogMapperProvider == null
                ? null : automationExecutionLogMapperProvider.getIfAvailable();
        if (mapper == null) {
            return item("automation_executor", LEVEL_ATTENTION, "自动化执行日志组件不可用", null,
                    "检查自动化执行日志 Mapper 装配状态");
        }
        try {
            List<AutomationExecutionLog> logs = mapper.selectList(new QueryWrapper<AutomationExecutionLog>()
                    .orderByDesc("executed_at")
                    .last("LIMIT 1"));
            if (logs == null || logs.isEmpty()) {
                return item("automation_executor", LEVEL_ATTENTION, "暂无自动化执行记录", null,
                        "确认自动化执行器已接入执行日志");
            }
            AutomationExecutionLog latest = logs.get(0);
            String status = defaultString(latest.getStatus()).toLowerCase(Locale.ROOT);
            if ("failed".equals(status)) {
                return item("automation_executor", LEVEL_ABNORMAL, "最近自动化执行失败",
                        timeText(latest.getExecutedAt()), "查看自动化执行日志并处理失败规则");
            }
            if ("success".equals(status) || "skipped".equals(status)) {
                return item("automation_executor", LEVEL_NORMAL, "最近自动化执行完成",
                        timeText(latest.getExecutedAt()), "无需处理");
            }
            return item("automation_executor", LEVEL_ATTENTION, "最近自动化执行状态需关注",
                    timeText(latest.getExecutedAt()), "核对自动化执行状态枚举");
        } catch (RuntimeException ex) {
            return item("automation_executor", LEVEL_ABNORMAL, "自动化执行状态查询失败", null,
                    "检查自动化执行日志表和 Mapper 状态", "errorSummary", sanitizeErrorSummary(ex));
        }
    }

    /**
     * 汇总最近导出失败任务，第一版只读取内存任务摘要，不返回租户业务明细或文件名。
     */
    private Map<String, Object> reportExportHealth() {
        if (tenantReportExportAuditService == null) {
            return item("report_export", LEVEL_ATTENTION, "导出任务记录组件不可用", null,
                    "检查导出审计服务装配状态");
        }
        Map<String, Object> failedTask = tenantReportExportAuditService.recentFailedTaskForPlatform();
        if (failedTask == null) {
            return item("report_export", LEVEL_NORMAL, "暂无导出失败任务", null,
                    "无需处理");
        }
        return item("report_export", LEVEL_ABNORMAL, "最近导出任务失败",
                stringValue(failedTask.get("createdAt")), "查看租户侧导出任务记录并处理失败原因");
    }

    /**
     * 汇总租户初始化任务状态，仅输出失败和待处理数量，不暴露租户编号或初始化错误原文。
     */
    private Map<String, Object> tenantInitializationHealth() {
        TenantInitializationStatusMapper mapper = tenantInitializationStatusMapperProvider == null
                ? null : tenantInitializationStatusMapperProvider.getIfAvailable();
        if (mapper == null) {
            return item("tenant_initialization", LEVEL_ATTENTION, "租户初始化状态组件不可用", null,
                    "检查租户初始化状态 Mapper 装配状态");
        }
        try {
            List<TenantInitializationStatus> rows = mapper.selectList(new QueryWrapper<TenantInitializationStatus>()
                    .orderByDesc("updated_at")
                    .last("LIMIT 50"));
            if (rows == null || rows.isEmpty()) {
                return item("tenant_initialization", LEVEL_ATTENTION, "暂无租户初始化状态记录", null,
                        "确认租户初始化流程已写入状态记录");
            }
            int failedCount = 0;
            int pendingCount = 0;
            LocalDateTime latestAt = null;
            for (TenantInitializationStatus row : rows) {
                if (row == null) {
                    continue;
                }
                String status = defaultString(row.getStatus()).toLowerCase(Locale.ROOT);
                if ("failed".equals(status)) {
                    failedCount++;
                } else if ("pending".equals(status) || "processing".equals(status)) {
                    pendingCount++;
                }
                latestAt = latest(latestAt, row.getUpdatedAt());
                latestAt = latest(latestAt, row.getInitializedAt());
                latestAt = latest(latestAt, row.getCreatedAt());
            }
            if (failedCount > 0) {
                return item("tenant_initialization", LEVEL_ABNORMAL,
                        "租户初始化存在失败 " + failedCount + " 个、待处理 " + pendingCount + " 个",
                        timeText(latestAt), "处理失败初始化任务并按需重试");
            }
            if (pendingCount > 0) {
                return item("tenant_initialization", LEVEL_ATTENTION,
                        "租户初始化存在待处理 " + pendingCount + " 个",
                        timeText(latestAt), "关注初始化任务是否长期未完成");
            }
            return item("tenant_initialization", LEVEL_NORMAL, "租户初始化任务正常",
                    timeText(latestAt), "无需处理");
        } catch (RuntimeException ex) {
            return item("tenant_initialization", LEVEL_ABNORMAL, "租户初始化状态查询失败", null,
                    "检查初始化状态表和 Mapper 状态", "errorSummary", sanitizeErrorSummary(ex));
        }
    }

    /**
     * 按健康项等级计算整体等级，异常优先，其次关注。
     */
    private String overallLevel(List<Map<String, Object>> items) {
        boolean attention = false;
        for (Map<String, Object> item : items) {
            Object level = item.get("level");
            if (LEVEL_ABNORMAL.equals(level)) {
                return LEVEL_ABNORMAL;
            }
            if (LEVEL_ATTENTION.equals(level)) {
                attention = true;
            }
        }
        return attention ? LEVEL_ATTENTION : LEVEL_NORMAL;
    }

    /**
     * 写入平台健康查看审计，不拼接错误摘要、建议动作或底层配置，避免敏感诊断信息二次落库。
     */
    private void writeHealthViewedAudit(Long actorUserId, Map<String, Object> health) {
        if (platformAuditWriter == null || actorUserId == null || health == null) {
            return;
        }
        platformAuditWriter.write(actorUserId, "platform.ops_health_viewed",
                "平台查看系统健康检查，actorUserId=" + actorUserId
                        + "，overallLevel=" + health.get("overallLevel")
                        + "，modules=" + healthModuleLevelSummary(health.get("items")));
    }

    /**
     * 生成模块等级摘要，只取模块编码和等级字段，不读取 summary、errorSummary 或建议动作。
     */
    @SuppressWarnings("unchecked")
    private String healthModuleLevelSummary(Object itemsValue) {
        if (!(itemsValue instanceof List)) {
            return "none";
        }
        List<?> items = (List<?>) itemsValue;
        List<String> summaries = new ArrayList<>();
        for (Object itemValue : items) {
            if (!(itemValue instanceof Map)) {
                continue;
            }
            Map<String, Object> item = (Map<String, Object>) itemValue;
            summaries.add(stringValue(item.get("module")) + "=" + stringValue(item.get("level")));
        }
        return summaries.isEmpty() ? "none" : String.join("|", summaries);
    }

    /**
     * 构造单个健康检查项，固定字段便于后续平台只读 API 直接复用。
     */
    private Map<String, Object> item(String module, String level, String summary, String lastSeenAt,
                                     String suggestedAction, Object... extraValues) {
        Map<String, Object> data = row(
                "module", module,
                "level", level,
                "summary", summary,
                "checkedAt", LocalDateTime.now().toString(),
                "lastSeenAt", lastSeenAt,
                "suggestedAction", suggestedAction
        );
        for (int i = 0; i + 1 < extraValues.length; i += 2) {
            data.put(String.valueOf(extraValues[i]), extraValues[i + 1]);
        }
        return data;
    }

    /**
     * 脱敏健康检查异常摘要，避免输出连接串、SQL、路径、Token、密钥或堆栈。
     */
    private String sanitizeErrorSummary(Throwable error) {
        if (error == null) {
            return null;
        }
        String message = error.getMessage() == null ? "" : error.getMessage();
        String summary = error.getClass().getSimpleName() + ": " + message;
        summary = summary.replaceAll("[\\r\\n\\t]+", " ");
        summary = JDBC_URL_PATTERN.matcher(summary).replaceAll("[REDACTED]");
        summary = SQL_DETAIL_PATTERN.matcher(summary).replaceAll("[REDACTED]");
        summary = SENSITIVE_PAIR_PATTERN.matcher(summary).replaceAll("[REDACTED]");
        summary = WINDOWS_PATH_PATTERN.matcher(summary).replaceAll("[REDACTED]");
        summary = summary.trim();
        if (summary.length() <= ERROR_SUMMARY_LIMIT) {
            return summary;
        }
        return summary.substring(0, ERROR_SUMMARY_LIMIT - 3) + "...";
    }

    /**
     * 将字节数转换为粗粒度容量摘要，避免输出底层文件系统路径。
     */
    private String humanSize(long bytes) {
        double gb = bytes / 1024D / 1024D / 1024D;
        if (gb >= 1D) {
            return String.format(Locale.ROOT, "%.1f GB", gb);
        }
        double mb = bytes / 1024D / 1024D;
        return String.format(Locale.ROOT, "%.0f MB", mb);
    }

    /**
     * 取两个时间中的较晚值，用于聚合最近任务时间。
     */
    private LocalDateTime latest(LocalDateTime current, LocalDateTime candidate) {
        if (candidate == null) {
            return current;
        }
        return current == null || candidate.isAfter(current) ? candidate : current;
    }

    /**
     * 将时间转换为接口文本，空时间保持 null，避免伪造任务最近时间。
     */
    private String timeText(LocalDateTime time) {
        return time == null ? null : time.toString();
    }

    /**
     * 判断字符串是否为空白，配置项为空时走关注等级。
     */
    private boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }

    /**
     * 返回非空字符串，便于状态枚举做大小写归一化。
     */
    private String defaultString(String value) {
        return value == null ? "" : value.trim();
    }

    /**
     * 将对象转成字符串，空值保持 null，避免向响应写入 "null" 文本。
     */
    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    /**
     * 构造有序 Map，保持平台响应字段顺序稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
