package com.aicode.saas.service;

import com.aicode.saas.module.tenant.mapper.PlatformOpsEventMapper;
import com.aicode.saas.module.tenant.model.PlatformOpsEvent;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台任务失败聚合服务，将自动化、导出、初始化和文件清理失败统一收敛为平台异常事件。
 */
@Service
public class PlatformOpsTaskFailureService {
    private static final List<String> SUPPORTED_MODULES = Arrays.asList(
            "automation", "report_export", "tenant_initialization", "file_cleanup");

    private final PlatformOpsEventService opsEventService;
    private final ObjectProvider<PlatformOpsEventMapper> eventMapperProvider;

    /**
     * 注入任务失败聚合依赖，事件写入复用平台异常事件服务，查询直接读取聚合事件表。
     */
    @Autowired
    public PlatformOpsTaskFailureService(PlatformOpsEventService opsEventService,
                                         ObjectProvider<PlatformOpsEventMapper> eventMapperProvider) {
        this.opsEventService = opsEventService;
        this.eventMapperProvider = eventMapperProvider;
    }

    /**
     * 记录自动化执行失败，摘要只保留规则编码和脱敏失败原因。
     */
    @Transactional(rollbackFor = Exception.class)
    public PlatformOpsEvent recordAutomationFailure(Long tenantId, String ruleCode, String failureReason,
                                                    String severity, LocalDateTime failedAt) {
        return recordFailure(tenantId, "automation", "automation_failed", severity,
                "自动化执行失败，ruleCode=" + safeCode(ruleCode) + "，reason=" + scrubBusinessDetail(failureReason),
                failedAt);
    }

    /**
     * 记录报表导出失败，摘要不保存报表筛选明细、导出文件路径或凭据。
     */
    @Transactional(rollbackFor = Exception.class)
    public PlatformOpsEvent recordReportExportFailure(Long tenantId, String reportType, String failureReason,
                                                      LocalDateTime failedAt) {
        return recordFailure(tenantId, "report_export", "report_export_failed", "warning",
                "报表导出失败，reportType=" + safeCode(reportType) + "，reason=" + scrubBusinessDetail(failureReason),
                failedAt);
    }

    /**
     * 记录租户初始化失败，摘要只保留模板版本和脱敏错误，不暴露初始化业务明细。
     */
    @Transactional(rollbackFor = Exception.class)
    public PlatformOpsEvent recordTenantInitializationFailure(Long tenantId, String templateVersion,
                                                              String failureReason, LocalDateTime failedAt) {
        return recordFailure(tenantId, "tenant_initialization", "tenant_initialization_failed", "critical",
                "租户初始化失败，templateVersion=" + safeCode(templateVersion)
                        + "，reason=" + scrubBusinessDetail(failureReason), failedAt);
    }

    /**
     * 记录文件清理失败，摘要只保留清理范围编码和脱敏错误，不保存附件路径或文件名。
     */
    @Transactional(rollbackFor = Exception.class)
    public PlatformOpsEvent recordFileCleanupFailure(Long tenantId, String cleanupScope, String failureReason,
                                                     LocalDateTime failedAt) {
        return recordFailure(tenantId, "file_cleanup", "file_cleanup_failed", "warning",
                "文件清理失败，cleanupScope=" + safeCode(cleanupScope)
                        + "，reason=" + scrubBusinessDetail(failureReason), failedAt);
    }

    /**
     * 查询任务失败聚合记录，支持按租户、模块、严重级别和最近发生时间窗口筛选。
     */
    public List<Map<String, Object>> taskFailures(Long tenantId, String module, String severity,
                                                  LocalDateTime from, LocalDateTime to) {
        QueryWrapper<PlatformOpsEvent> query = new QueryWrapper<PlatformOpsEvent>()
                .in("module", SUPPORTED_MODULES);
        if (tenantId != null) {
            query.eq("tenant_id", tenantId);
        }
        String safeModule = optionalString(module);
        if (safeModule != null) {
            requireSupportedModule(safeModule);
            query.eq("module", safeModule);
        }
        String safeSeverity = optionalString(severity);
        if (safeSeverity != null) {
            PlatformOpsEvent.normalizeSeverity(safeSeverity);
            query.eq("severity", safeSeverity);
        }
        if (from != null) {
            query.ge("last_occurred_at", from);
        }
        if (to != null) {
            query.le("last_occurred_at", to);
        }
        query.orderByDesc("last_occurred_at").last("limit 500");
        List<PlatformOpsEvent> events = requireEventMapper().selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        if (events == null) {
            return rows;
        }
        for (PlatformOpsEvent event : events) {
            if (event != null) {
                rows.add(eventRow(event));
            }
        }
        return rows;
    }

    /**
     * 统一记录任务失败，确保所有任务失败入口都写入平台异常事件聚合表。
     */
    private PlatformOpsEvent recordFailure(Long tenantId, String module, String eventType, String severity,
                                           String summary, LocalDateTime failedAt) {
        if (opsEventService == null) {
            throw new IllegalStateException("平台异常事件服务不可用");
        }
        return opsEventService.recordEvent(tenantId, module, eventType, severity, summary, failedAt);
    }

    /**
     * 对租户业务字段做粗粒度屏蔽，避免失败摘要保存客户、联系人、附件等业务明细原文。
     */
    private String scrubBusinessDetail(String value) {
        String text = value == null ? "" : value;
        text = text.replaceAll("(?i)(customerName|customerId|contactName|leadName|attachmentName|fileName)\\s*[:=]\\s*[^\\s，,；;]+",
                "[业务明细已脱敏]");
        text = text.replaceAll("(客户名称|客户ID|联系人|线索名称|附件名|文件名)\\s*[:=：]\\s*[^\\s，,；;]+",
                "[业务明细已脱敏]");
        return text;
    }

    /**
     * 标准化来源编码，异常字符统一写入 unknown，避免自由文本污染摘要维度。
     */
    private String safeCode(String value) {
        String text = optionalString(value);
        if (text == null || !text.matches("[A-Za-z0-9_.-]{1,64}")) {
            return "unknown";
        }
        return text;
    }

    /**
     * 校验任务失败模块必须属于当前支线约定的四类来源。
     */
    private void requireSupportedModule(String module) {
        if (!SUPPORTED_MODULES.contains(module)) {
            throw new IllegalArgumentException("任务失败模块不支持");
        }
    }

    /**
     * 将平台异常事件转换为任务失败聚合行，不返回摘要指纹或原始失败明细。
     */
    private Map<String, Object> eventRow(PlatformOpsEvent event) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("eventId", event.getId());
        row.put("tenantId", event.getTenantId());
        row.put("module", event.getModule());
        row.put("eventType", event.getEventType());
        row.put("severity", event.getSeverity());
        row.put("status", event.getStatus());
        row.put("summary", event.getSummary());
        row.put("firstOccurredAt", event.getFirstOccurredAt());
        row.put("lastOccurredAt", event.getLastOccurredAt());
        row.put("occurrenceCount", event.getOccurrenceCount());
        row.put("handledByUserId", event.getHandledByUserId());
        row.put("handledAt", event.getHandledAt());
        row.put("handlingRemark", event.getHandlingRemark());
        return row;
    }

    /**
     * 获取平台异常事件 Mapper，查询失败记录时缺失组件必须显式暴露。
     */
    private PlatformOpsEventMapper requireEventMapper() {
        PlatformOpsEventMapper mapper = eventMapperProvider == null ? null : eventMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("平台异常事件组件不可用");
        }
        return mapper;
    }

    /**
     * 读取可选字符串参数，空字符串统一视为未传。
     */
    private String optionalString(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        return text.isEmpty() ? null : text;
    }
}
