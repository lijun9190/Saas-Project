package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.tenant.mapper.PlatformOpsEventMapper;
import com.aicode.saas.module.tenant.model.PlatformOpsEvent;
import com.aicode.saas.service.support.ConsoleAuditDetailSanitizer;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 平台异常事件服务，负责将失败明细收敛为脱敏、可聚合的运营异常事件。
 */
@Service
public class PlatformOpsEventService {
    private static final int SUMMARY_LIMIT = 500;
    private static final int CODE_LIMIT = 64;
    private static final List<String> HANDLE_STATUSES = Arrays.asList("processing", "resolved", "ignored");
    private static final List<String> ACTIVE_STATUSES = Arrays.asList("pending", "processing");

    private final ObjectProvider<PlatformOpsEventMapper> eventMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入平台异常事件服务依赖，Mapper 缺失时通过显式异常暴露配置问题。
     */
    public PlatformOpsEventService(ObjectProvider<PlatformOpsEventMapper> eventMapperProvider) {
        this(eventMapperProvider, null, null);
    }

    /**
     * 注入平台异常事件服务完整依赖，处理状态变更时需要权限校验和平台审计。
     */
    @Autowired
    public PlatformOpsEventService(ObjectProvider<PlatformOpsEventMapper> eventMapperProvider,
                                   ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                   RbacPermissionService rbacPermissionService) {
        this.eventMapperProvider = eventMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 按当前时间记录平台异常事件，重复摘要指纹会聚合到既有事件。
     */
    @Transactional(rollbackFor = Exception.class)
    public PlatformOpsEvent recordEvent(Long tenantId, String module, String eventType, String severity,
                                        String rawSummary) {
        return recordEvent(tenantId, module, eventType, severity, rawSummary, LocalDateTime.now());
    }

    /**
     * 按指定发生时间记录平台异常事件，便于任务执行器和测试传入真实失败时间。
     */
    @Transactional(rollbackFor = Exception.class)
    public PlatformOpsEvent recordEvent(Long tenantId, String module, String eventType, String severity,
                                        String rawSummary, LocalDateTime occurredAt) {
        Long safeTenantId = requireTenantId(tenantId);
        String safeModule = normalizeCode(module, "事件模块不能为空");
        String safeEventType = normalizeCode(eventType, "事件类型不能为空");
        String safeSeverity = PlatformOpsEvent.normalizeSeverity(severity);
        LocalDateTime eventTime = occurredAt == null ? LocalDateTime.now() : occurredAt;
        String summary = sanitizeSummary(rawSummary);
        String fingerprint = summaryFingerprint(summary);
        PlatformOpsEventMapper eventMapper = requireEventMapper();
        PlatformOpsEvent existing = eventMapper.selectOne(new QueryWrapper<PlatformOpsEvent>()
                .eq("tenant_id", safeTenantId)
                .eq("module", safeModule)
                .eq("event_type", safeEventType)
                .eq("summary_fingerprint", fingerprint)
                .last("limit 1"));
        if (existing != null) {
            existing.mergeOccurrence(safeSeverity, summary, eventTime);
            eventMapper.updateById(existing);
            return existing;
        }
        PlatformOpsEvent event = new PlatformOpsEvent(null, safeTenantId, safeModule, safeEventType, safeSeverity,
                "pending", summary, fingerprint, eventTime, eventTime, 1);
        eventMapper.insert(event);
        return event;
    }

    /**
     * 平台运营处理异常事件，状态、处理人、处理时间和脱敏备注会写回事件表并记录平台审计。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> handleEvent(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                           Long eventId, String status, String remark) {
        requirePlatformOpsManagePermission(actorRoleScope, actorRoleCode);
        if (actorUserId == null) {
            throw new IllegalArgumentException("处理人不能为空");
        }
        if (eventId == null) {
            throw new IllegalArgumentException("异常事件ID不能为空");
        }
        String safeStatus = normalizeHandleStatus(status);
        String safeRemark = safeHandlingRemark(remark);
        PlatformOpsEventMapper eventMapper = requireEventMapper();
        AuditLogMapper auditLogMapper = requireAuditLogMapper();
        PlatformOpsEvent event = eventMapper.selectById(eventId);
        if (event == null) {
            throw new IllegalArgumentException("异常事件不存在");
        }
        event.handle(safeStatus, actorUserId, safeRemark, LocalDateTime.now());
        eventMapper.updateById(event);
        writeHandleAudit(auditLogMapper, actorUserId, event);
        return eventRow(event);
    }

    /**
     * 查询平台异常事件只读摘要，只输出租户、模块、状态、严重级别、数量和最近时间。
     */
    public List<Map<String, Object>> eventSummaryRows(String actorRoleScope, String actorRoleCode) {
        requirePlatformOpsViewPermission(actorRoleScope, actorRoleCode);
        PlatformOpsEventMapper mapper = eventMapper();
        List<Map<String, Object>> rows = new ArrayList<>();
        if (mapper == null) {
            return rows;
        }
        List<PlatformOpsEvent> events = mapper.selectList(new QueryWrapper<PlatformOpsEvent>()
                .in("status", ACTIVE_STATUSES)
                .orderByDesc("severity")
                .orderByDesc("last_occurred_at")
                .last("limit 500"));
        Map<String, EventSummaryBucket> buckets = new LinkedHashMap<>();
        if (events != null) {
            for (PlatformOpsEvent event : events) {
                if (event == null || !ACTIVE_STATUSES.contains(event.getStatus())) {
                    continue;
                }
                addSummaryEvent(buckets, event);
            }
        }
        for (EventSummaryBucket bucket : buckets.values()) {
            rows.add(bucket.toRow());
        }
        rows.sort(this::compareSummaryRow);
        return rows;
    }

    /**
     * 脱敏异常摘要，移除堆栈、连接串、本地路径、SQL 明细和凭据值后再限制长度。
     */
    public String sanitizeSummary(String rawSummary) {
        String text = rawSummary == null ? "" : rawSummary;
        text = removeStackTraceLines(text);
        text = text.replaceAll("(?i)jdbc:[^\\s，,；;]+", "[连接串已脱敏]");
        text = text.replaceAll("[A-Za-z]:\\\\[^\\s，,；;]+", "[本地路径已脱敏]");
        text = text.replaceAll("(?i)(?<![A-Za-z0-9])/(?:home|var|tmp|opt|usr|etc|data|mnt|tenant|storage|upload|uploads)[^\\s，,；;]*",
                "[本地路径已脱敏]");
        text = text.replaceAll("(?i)(token|apikey|apiKey|secret|privateKey|password|authorization|access\\s+key|private\\s+key)\\s*[:=]\\s*[^\\s，,；;]+",
                "[敏感信息已脱敏]");
        text = text.replaceAll("(?i)bearer\\s+[^\\s，,；;]+", "[敏感信息已脱敏]");
        text = text.replaceAll("(密码|密钥|私钥|凭据|凭证)\\s*[:=：]\\s*[^\\s，,；;]+", "[敏感信息已脱敏]");
        text = text.replaceAll("(?i)\\b(select\\s+\\*\\s+from|insert\\s+into|update\\s+\\w+\\s+set|delete\\s+from)\\b[^；;]*",
                "[SQL明细已脱敏]");
        text = ConsoleAuditDetailSanitizer.maskContactField(text);
        text = text.replaceAll("\\s+", " ").trim();
        if (text.isEmpty()) {
            text = "异常摘要已脱敏";
        }
        if (text.length() > SUMMARY_LIMIT) {
            text = text.substring(0, SUMMARY_LIMIT);
        }
        return text;
    }

    /**
     * 基于脱敏摘要计算稳定 SHA-256 指纹，用于同类重复事件聚合。
     */
    public String summaryFingerprint(String sanitizedSummary) {
        String value = sanitizedSummary == null ? "" : sanitizedSummary.trim().toLowerCase(Locale.ROOT);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder fingerprint = new StringBuilder();
            for (byte current : bytes) {
                fingerprint.append(String.format("%02x", current));
            }
            return fingerprint.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("摘要指纹算法不可用", ex);
        }
    }

    /**
     * 校验调用方必须来自平台后台并具备平台运营处置权限。
     */
    private void requirePlatformOpsManagePermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("当前角色无权处理平台异常事件");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), "platform.tenant.manage");
    }

    /**
     * 校验调用方必须来自平台后台并具备平台租户管理权限，异常摘要仍属于平台运维只读数据。
     */
    private void requirePlatformOpsViewPermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("当前角色无权访问平台异常事件摘要");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), "platform.tenant.manage");
    }

    /**
     * 处理状态只允许处理中、已处理和忽略，pending 只作为新事件默认状态。
     */
    private String normalizeHandleStatus(String status) {
        String value = optionalString(status);
        if (!HANDLE_STATUSES.contains(value)) {
            throw new IllegalArgumentException("异常事件处理状态不支持");
        }
        return value;
    }

    /**
     * 校验处理备注必须存在且不包含连接串、路径、密码、Token、密钥或外部凭据。
     */
    private String safeHandlingRemark(String remark) {
        String text = optionalString(remark);
        if (text == null) {
            throw new IllegalArgumentException("处理备注不能为空");
        }
        String lowered = text.toLowerCase(Locale.ROOT);
        if (ConsoleAuditDetailSanitizer.containsSensitiveCredential(text)
                || lowered.contains("jdbc:")
                || text.matches(".*[A-Za-z]:\\\\.*")
                || lowered.matches(".*(?<![a-z0-9])/(home|var|tmp|opt|usr|etc|data|mnt|tenant|storage|upload|uploads)/?.*")) {
            throw new IllegalArgumentException("处理备注不得包含密码、Token、密钥、连接串、本地路径或外部凭据");
        }
        return text.length() > SUMMARY_LIMIT ? text.substring(0, SUMMARY_LIMIT) : text;
    }

    /**
     * 写入平台异常事件处置审计，审计只包含事件 ID、状态和处理人，不拼接异常原摘要。
     */
    private void writeHandleAudit(AuditLogMapper auditLogMapper, Long actorUserId, PlatformOpsEvent event) {
        AuditLog auditLog = new AuditLog(null, null, actorUserId, "platform.ops_event_handled",
                "eventId=" + event.getId()
                        + "，status=" + event.getStatus()
                        + "，handledByUserId=" + actorUserId
                        + "，handledAt=" + event.getHandledAt()
                        + "，handlingRemark=" + ConsoleAuditDetailSanitizer.sanitize(event.getHandlingRemark()));
        auditLog.markObject("platform_ops_event", event.getId(), "normal");
        auditLogMapper.insert(auditLog);
    }

    /**
     * 将平台异常事件转换为处置返回行，不返回摘要指纹和原始失败明细。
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
     * 向异常事件摘要桶追加一条事件，只聚合数量和最近时间，不保存摘要或指纹。
     */
    private void addSummaryEvent(Map<String, EventSummaryBucket> buckets, PlatformOpsEvent event) {
        String key = event.getTenantId() + "|" + event.getModule() + "|" + event.getSeverity() + "|"
                + event.getStatus();
        EventSummaryBucket bucket = buckets.get(key);
        if (bucket == null) {
            bucket = new EventSummaryBucket(event.getTenantId(), event.getModule(), event.getSeverity(),
                    event.getStatus());
            buckets.put(key, bucket);
        }
        bucket.add(event.getOccurrenceCount(), event.getLastOccurredAt());
    }

    /**
     * 按严重级别、状态和最近时间排序异常摘要，方便平台优先处理关键活动事件。
     */
    private int compareSummaryRow(Map<String, Object> first, Map<String, Object> second) {
        int severityCompare = Integer.compare(severityRank(String.valueOf(first.get("severity"))),
                severityRank(String.valueOf(second.get("severity"))));
        if (severityCompare != 0) {
            return severityCompare;
        }
        int statusCompare = Integer.compare(statusRank(String.valueOf(first.get("status"))),
                statusRank(String.valueOf(second.get("status"))));
        if (statusCompare != 0) {
            return statusCompare;
        }
        return String.valueOf(second.get("latestAt")).compareTo(String.valueOf(first.get("latestAt")));
    }

    /**
     * 严重级别排序，critical 优先，其次 warning，最后 info。
     */
    private int severityRank(String severity) {
        if ("critical".equals(severity)) {
            return 0;
        }
        if ("warning".equals(severity)) {
            return 1;
        }
        return 2;
    }

    /**
     * 处理状态排序，待处理优先于处理中。
     */
    private int statusRank(String status) {
        return "pending".equals(status) ? 0 : 1;
    }

    /**
     * 去除 Java 堆栈展开行，只保留首层业务摘要用于运营排查。
     */
    private String removeStackTraceLines(String rawSummary) {
        StringBuilder builder = new StringBuilder();
        String[] lines = rawSummary.split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line == null ? "" : line.trim();
            if (trimmed.isEmpty() || isStackTraceLine(trimmed)) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(trimmed);
        }
        return builder.toString();
    }

    /**
     * 识别典型堆栈展开行，避免平台异常事件保存完整调用栈。
     */
    private boolean isStackTraceLine(String line) {
        return line.startsWith("at ")
                || line.startsWith("Caused by:")
                || line.startsWith("Suppressed:")
                || line.matches("\\.\\.\\.\\s+\\d+\\s+more");
    }

    /**
     * 校验平台异常事件必须绑定租户，避免聚合维度缺失导致跨租户混合。
     */
    private Long requireTenantId(Long tenantId) {
        if (tenantId == null) {
            throw new IllegalArgumentException("租户ID不能为空");
        }
        return tenantId;
    }

    /**
     * 标准化模块和事件类型编码，保证聚合键稳定且不接收自由文本。
     */
    private String normalizeCode(String value, String message) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        if (text.length() > CODE_LIMIT || !text.matches("[A-Za-z0-9_.-]+")) {
            throw new IllegalArgumentException("异常事件编码不合法");
        }
        return text;
    }

    /**
     * 获取平台异常事件 Mapper，便于单元测试隔离真实数据库。
     */
    private PlatformOpsEventMapper requireEventMapper() {
        PlatformOpsEventMapper mapper = eventMapperProvider == null ? null : eventMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("平台异常事件组件不可用");
        }
        return mapper;
    }

    /**
     * 获取可选异常事件 Mapper，只读摘要在缺少组件时返回空列表而不是暴露租户明细。
     */
    private PlatformOpsEventMapper eventMapper() {
        return eventMapperProvider == null ? null : eventMapperProvider.getIfAvailable();
    }

    /**
     * 获取审计 Mapper，异常事件处理必须形成平台审计记录。
     */
    private AuditLogMapper requireAuditLogMapper() {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("平台审计组件不可用");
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

    /**
     * 异常事件摘要聚合桶，只保存平台可展示的聚合字段。
     */
    private static class EventSummaryBucket {
        private final Long tenantId;
        private final String module;
        private final String severity;
        private final String status;
        private long eventCount;
        private long occurrenceCount;
        private LocalDateTime latestAt;

        /**
         * 初始化按租户、模块、严重级别和状态分组的摘要桶。
         */
        private EventSummaryBucket(Long tenantId, String module, String severity, String status) {
            this.tenantId = tenantId;
            this.module = module;
            this.severity = severity;
            this.status = status;
        }

        /**
         * 累加事件记录数量和原始发生次数，并推进最近发生时间。
         */
        private void add(Integer occurrences, LocalDateTime occurredAt) {
            eventCount++;
            occurrenceCount += occurrences == null || occurrences < 1 ? 1L : occurrences;
            if (occurredAt != null && (latestAt == null || occurredAt.isAfter(latestAt))) {
                latestAt = occurredAt;
            }
        }

        /**
         * 转换为只读摘要行，不包含异常摘要、指纹、处置备注或底层路径。
         */
        private Map<String, Object> toRow() {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("tenantId", tenantId);
            row.put("module", module);
            row.put("severity", severity);
            row.put("severityLabel", severityLabel(severity));
            row.put("status", status);
            row.put("statusLabel", statusLabel(status));
            row.put("eventCount", eventCount);
            row.put("occurrenceCount", occurrenceCount);
            row.put("latestAt", latestAt == null ? null : latestAt.toString());
            row.put("trend", occurrenceCount >= 3 || eventCount >= 2 ? "increasing" : "active");
            row.put("suggestedAction", suggestedAction(severity));
            return row;
        }

        /**
         * 将严重级别转换为平台运营可读标签。
         */
        private String severityLabel(String severity) {
            if ("critical".equals(severity)) {
                return "严重";
            }
            if ("warning".equals(severity)) {
                return "关注";
            }
            return "提示";
        }

        /**
         * 将活动状态转换为平台运营可读标签。
         */
        private String statusLabel(String status) {
            return "processing".equals(status) ? "处理中" : "待处理";
        }

        /**
         * 根据严重级别给出处理建议，建议只描述运营动作，不展开异常明细。
         */
        private String suggestedAction(String severity) {
            if ("critical".equals(severity)) {
                return "优先处理高严重级别异常事件并跟进重复发生原因";
            }
            return "跟进未关闭异常事件并确认处置进展";
        }
    }
}
