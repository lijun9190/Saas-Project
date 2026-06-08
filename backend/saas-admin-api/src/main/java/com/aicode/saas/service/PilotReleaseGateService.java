package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.TenantImportJobMapper;
import com.aicode.saas.module.crm.model.TenantImportJob;
import com.aicode.saas.module.rbac.mapper.RolePermissionMapper;
import com.aicode.saas.module.rbac.model.RolePermission;
import com.aicode.saas.module.tenant.mapper.PilotReleaseGateMapper;
import com.aicode.saas.module.tenant.mapper.PilotReleaseReadinessSnapshotMapper;
import com.aicode.saas.module.tenant.mapper.PlatformTenantDeliveryStatusMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PilotReleaseGate;
import com.aicode.saas.module.tenant.model.PilotReleaseReadinessSnapshot;
import com.aicode.saas.module.tenant.model.PlatformTenantDeliveryStatus;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.support.PlatformAuditWriter;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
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
 * 试点发布门禁服务，负责平台侧初始化、检查和豁免准商业试点准入项。
 */
@Service
public class PilotReleaseGateService {
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();
    private static final List<String> GATE_ITEMS = Arrays.asList(
            "tenant_initialization",
            "configuration_completion",
            "data_import",
            "permission_assignment",
            "system_health",
            "security_ops",
            "backup_drill_record",
            "core_flow_validation"
    );
    private static final List<String> GATE_STATUSES = Arrays.asList(
            "unchecked",
            "passed",
            "warning",
            "blocked",
            "waived"
    );
    private static final List<String> REQUIRED_TENANT_PERMISSIONS = Arrays.asList(
            "member.manage",
            "crm.customer.manage",
            "crm.opportunity.manage"
    );

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PilotReleaseGateMapper> gateMapperProvider;
    private final PlatformAuditWriter platformAuditWriter;
    private final RbacPermissionService rbacPermissionService;
    private final ObjectProvider<PlatformTenantDeliveryStatusMapper> deliveryStatusMapperProvider;
    private final ObjectProvider<PilotReleaseReadinessSnapshotMapper> readinessSnapshotMapperProvider;
    private final ObjectProvider<TenantImportJobMapper> importJobMapperProvider;
    private final ObjectProvider<RolePermissionMapper> rolePermissionMapperProvider;
    private final ObjectProvider<PlatformTenantDeliveryService> deliveryServiceProvider;
    private final ObjectProvider<PlatformSystemHealthService> systemHealthServiceProvider;
    private final ObjectProvider<PlatformOpsEventService> opsEventServiceProvider;
    private final ObjectProvider<PlatformOpsCapacityService> capacityServiceProvider;

    /**
     * 注入门禁服务依赖，平台权限、租户存在性和审计写入都在服务端统一处理。
     */
    public PilotReleaseGateService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                   ObjectProvider<PilotReleaseGateMapper> gateMapperProvider,
                                   ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                   RbacPermissionService rbacPermissionService) {
        this(tenantMapperProvider, gateMapperProvider, auditLogMapperProvider, rbacPermissionService,
                null, null, null, null, null, null, null, null);
    }

    /**
     * 注入发布前检查聚合依赖，所有外部服务只读取平台可见摘要，不返回租户业务明细。
     */
    @Autowired
    public PilotReleaseGateService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                   ObjectProvider<PilotReleaseGateMapper> gateMapperProvider,
                                   ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                   RbacPermissionService rbacPermissionService,
                                   ObjectProvider<PlatformTenantDeliveryStatusMapper> deliveryStatusMapperProvider,
                                   ObjectProvider<PilotReleaseReadinessSnapshotMapper> readinessSnapshotMapperProvider,
                                   ObjectProvider<TenantImportJobMapper> importJobMapperProvider,
                                   ObjectProvider<RolePermissionMapper> rolePermissionMapperProvider,
                                   ObjectProvider<PlatformTenantDeliveryService> deliveryServiceProvider,
                                   ObjectProvider<PlatformSystemHealthService> systemHealthServiceProvider,
                                   ObjectProvider<PlatformOpsEventService> opsEventServiceProvider,
                                   ObjectProvider<PlatformOpsCapacityService> capacityServiceProvider) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.gateMapperProvider = gateMapperProvider;
        this.platformAuditWriter = new PlatformAuditWriter(auditLogMapperProvider);
        this.rbacPermissionService = rbacPermissionService;
        this.deliveryStatusMapperProvider = deliveryStatusMapperProvider;
        this.readinessSnapshotMapperProvider = readinessSnapshotMapperProvider;
        this.importJobMapperProvider = importJobMapperProvider;
        this.rolePermissionMapperProvider = rolePermissionMapperProvider;
        this.deliveryServiceProvider = deliveryServiceProvider;
        this.systemHealthServiceProvider = systemHealthServiceProvider;
        this.opsEventServiceProvider = opsEventServiceProvider;
        this.capacityServiceProvider = capacityServiceProvider;
    }

    /**
     * 初始化或补齐租户试点发布门禁项，缺失项按未检查状态创建，不覆盖已有检查结论。
     */
    @Transactional(rollbackFor = Exception.class)
    public List<Map<String, Object>> ensureGateChecklist(Long actorUserId, String actorRoleScope,
                                                         String actorRoleCode, Long tenantId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        PilotReleaseGateMapper gateMapper = requireGateMapper();
        Map<String, PilotReleaseGate> existingByItem = currentGateMap(gateMapper, tenant.getId());
        List<PilotReleaseGate> orderedGates = new ArrayList<>();
        int createdCount = 0;
        for (String gateItem : GATE_ITEMS) {
            PilotReleaseGate gate = existingByItem.get(gateItem);
            if (gate == null) {
                gate = new PilotReleaseGate(null, tenant.getId(), gateItem);
                gateMapper.insert(gate);
                createdCount++;
            }
            orderedGates.add(gate);
        }
        if (createdCount > 0) {
            writeGateAudit(actorUserId, tenant.getId(), "pilot_release_gate.initialized",
                    "初始化试点发布门禁，新增项数=" + createdCount);
        }
        return gateRows(orderedGates);
    }

    /**
     * 查询租户当前试点发布门禁项，返回平台工作台可直接使用的只读字段。
     */
    public List<Map<String, Object>> gateChecklist(String actorRoleScope, String actorRoleCode, Long tenantId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        return gateRows(currentGateRows(requireGateMapper(), tenant.getId()));
    }

    /**
     * 聚合租户发布前检查结果，输出是否可进入试点、阻塞项、警告项和建议动作。
     */
    public Map<String, Object> releaseReadinessSummary(String actorRoleScope, String actorRoleCode, Long tenantId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        return buildReadinessSummary(actorRoleScope, actorRoleCode, tenant);
    }

    /**
     * 手动刷新发布前检查并记录快照，快照只保存脱敏聚合摘要，不保存客户、配置值或异常明细。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> refreshReleaseReadinessSnapshot(Long actorUserId, String actorRoleScope,
                                                               String actorRoleCode, Long tenantId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        Map<String, Object> summary = buildReadinessSummary(actorRoleScope, actorRoleCode, tenant);
        List<Map<String, Object>> blockingItems = itemList(summary.get("blockingItems"));
        List<Map<String, Object>> warningItems = itemList(summary.get("warningItems"));
        PilotReleaseReadinessSnapshot snapshot = new PilotReleaseReadinessSnapshot(null, tenant.getId(),
                String.valueOf(summary.get("readinessStatus")), blockingItems.size(), warningItems.size(),
                summaryJson(summary), actorUserId);
        requireReadinessSnapshotMapper().insert(snapshot);
        writeGateAudit(actorUserId, tenant.getId(), "pilot_release_gate.readiness_refreshed",
                "刷新发布前检查快照，readinessStatus=" + summary.get("readinessStatus")
                        + "，blockingCount=" + blockingItems.size()
                        + "，warningCount=" + warningItems.size()
                        + "；仅记录内部试点准入摘要，不触发生产部署、计费或外部通知");
        return summary;
    }

    /**
     * 更新单个门禁项状态，阻塞和豁免状态会执行额外必填校验并写入平台审计。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateGateStatus(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                                Long tenantId, Long gateId, Map<String, Object> body) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        PilotReleaseGateMapper gateMapper = requireGateMapper();
        PilotReleaseGate gate = requireTenantGate(gateMapper, tenant.getId(), gateId);
        String status = normalizeStatus(firstPresent(body, "status", "gateStatus"));
        if ("unchecked".equals(status)) {
            gate.resetUnchecked();
        } else if ("waived".equals(status)) {
            markWaived(actorUserId, gate, body);
        } else {
            markChecked(actorUserId, gate, status, body);
        }
        gateMapper.updateById(gate);
        writeGateAudit(actorUserId, tenant.getId(), "pilot_release_gate.status_changed",
                "门禁项 " + gate.getGateItem() + " 状态更新为 " + status
                        + "；发布门禁仅用于内部试点准入判断，不触发生产部署、计费或外部通知");
        return gateRow(gate);
    }

    /**
     * 生成发布前检查聚合摘要，所有来源都只使用平台可见的状态、数量和等级字段。
     */
    private Map<String, Object> buildReadinessSummary(String actorRoleScope, String actorRoleCode, Tenant tenant) {
        Long tenantId = tenant.getId();
        List<Map<String, Object>> blockingItems = new ArrayList<>();
        List<Map<String, Object>> warningItems = new ArrayList<>();
        List<String> suggestedActions = new ArrayList<>();
        Map<String, Integer> gateStatusCounts = gateStatusCounts();
        collectGateSignals(tenantId, blockingItems, warningItems, gateStatusCounts);

        Map<String, Object> deliveryReadiness = deliveryReadiness(actorRoleScope, actorRoleCode, tenantId);
        String deliveryStatus = currentDeliveryStatus(tenantId);
        String initializationStatus = stringValue(deliveryReadiness.get("initializationStatus"), "unknown");
        int configurationCompletionPercent = intValue(deliveryReadiness.get("configurationCompletionPercent"));
        String administratorStatus = stringValue(deliveryReadiness.get("administratorStatus"), "unknown");
        collectDeliverySignals(initializationStatus, configurationCompletionPercent, administratorStatus,
                blockingItems, warningItems);
        collectDeliverySuggestions(deliveryReadiness.get("suggestions"), suggestedActions);

        Map<String, Object> importSummary = importSummary(tenantId);
        collectImportSignals(importSummary, blockingItems, warningItems);

        Map<String, Object> healthSummary = systemHealthSummary();
        collectHealthSignals(healthSummary, blockingItems, warningItems);

        Map<String, Object> opsSummary = opsEventSummary(actorRoleScope, actorRoleCode, tenantId);
        collectOpsEventSignals(opsSummary, blockingItems, warningItems);

        Map<String, Object> capacitySummary = capacitySummary(actorRoleScope, actorRoleCode, tenantId);
        collectCapacitySignals(capacitySummary, blockingItems, warningItems);

        Map<String, Object> keyPermissionSummary = keyPermissionSummary();
        collectPermissionSignals(keyPermissionSummary, warningItems);

        String readinessStatus = readinessStatus(blockingItems, warningItems);
        boolean canEnterPilot = "ready".equals(readinessStatus);
        appendDecisionActions(canEnterPilot, blockingItems, warningItems, suggestedActions);
        return row(
                "tenantId", tenantId,
                "tenantName", tenant.getName(),
                "canEnterPilot", canEnterPilot,
                "readinessStatus", readinessStatus,
                "deliveryStatus", deliveryStatus,
                "initializationStatus", initializationStatus,
                "configurationCompletionPercent", configurationCompletionPercent,
                "administratorStatus", administratorStatus,
                "gateStatusCounts", gateStatusCounts,
                "importSummary", importSummary,
                "systemHealthLevel", healthSummary.get("overallLevel"),
                "systemHealthModules", healthSummary.get("modules"),
                "securityOpsLevel", opsSummary.get("securityOpsLevel"),
                "criticalOpsEventCount", opsSummary.get("criticalOpsEventCount"),
                "activeOpsEventCount", opsSummary.get("activeOpsEventCount"),
                "capacityLevel", capacitySummary.get("capacityLevel"),
                "capacityMetricLevels", capacitySummary.get("metricLevels"),
                "keyPermissionStatus", keyPermissionSummary.get("status"),
                "assignedKeyPermissionCount", keyPermissionSummary.get("assignedCount"),
                "requiredKeyPermissionCount", REQUIRED_TENANT_PERMISSIONS.size(),
                "blockingItems", blockingItems,
                "warningItems", warningItems,
                "suggestedActions", suggestedActions,
                "checkedAt", LocalDateTime.now().toString()
        );
    }

    /**
     * 汇总当前门禁项状态，阻塞和未检查会进入阻塞项，警告会进入警告项。
     */
    private void collectGateSignals(Long tenantId, List<Map<String, Object>> blockingItems,
                                    List<Map<String, Object>> warningItems,
                                    Map<String, Integer> gateStatusCounts) {
        Map<String, PilotReleaseGate> gateMap = currentGateMap(requireGateMapper(), tenantId);
        for (String gateItem : GATE_ITEMS) {
            PilotReleaseGate gate = gateMap.get(gateItem);
            String status = gate == null ? "unchecked" : stringValue(gate.getStatus(), "unchecked");
            gateStatusCounts.put(status, gateStatusCounts.getOrDefault(status, 0) + 1);
            if ("blocked".equals(status)) {
                addUniqueItem(blockingItems, gateItem, "blocked",
                        stringValue(gate.getBlockReason(), "门禁项被标记为阻塞"),
                        "处理阻塞原因后重新检查门禁项");
            } else if ("unchecked".equals(status)) {
                addUniqueItem(blockingItems, gateItem, "unchecked",
                        "门禁项尚未检查", "完成该门禁项检查并记录结果");
            } else if ("warning".equals(status)) {
                addUniqueItem(warningItems, gateItem, "warning",
                        "门禁项存在警告", "确认警告项是否可接受并保留处理说明");
            }
        }
    }

    /**
     * 汇总交付准备度信号，只读取初始化状态、配置完成度和管理员状态。
     */
    private void collectDeliverySignals(String initializationStatus, int configurationCompletionPercent,
                                        String administratorStatus, List<Map<String, Object>> blockingItems,
                                        List<Map<String, Object>> warningItems) {
        if ("failed".equals(initializationStatus)) {
            addUniqueItem(blockingItems, "tenant_initialization", "blocked",
                    "租户初始化失败", "重新执行租户初始化模板并确认结果");
        } else if (!"success".equals(initializationStatus)) {
            addUniqueItem(warningItems, "tenant_initialization", "warning",
                    "租户初始化尚未成功", "确认初始化任务状态并按需重试");
        }
        if (configurationCompletionPercent < 100) {
            addUniqueItem(warningItems, "configuration_completion", "warning",
                    "配置完成度不足 100%", "补齐默认配置类别并重新刷新检查");
        }
        if ("missing".equals(administratorStatus)) {
            addUniqueItem(blockingItems, "permission_assignment", "blocked",
                    "未发现启用的租户管理员", "创建或启用租户管理员账号");
        } else if ("active_not_logged_in".equals(administratorStatus)) {
            addUniqueItem(warningItems, "permission_assignment", "warning",
                    "管理员账号尚未完成首次登录", "联系租户管理员完成首次登录");
        }
    }

    /**
     * 汇总导入任务状态，只输出任务数量和状态计数，不返回文件名、错误 JSON 或业务明细。
     */
    private Map<String, Object> importSummary(Long tenantId) {
        TenantImportJobMapper mapper = importJobMapper();
        int totalCount = 0;
        int successCount = 0;
        int partialCount = 0;
        int failedCount = 0;
        if (mapper != null) {
            List<TenantImportJob> jobs = mapper.selectList(new QueryWrapper<TenantImportJob>()
                    .eq("tenant_id", tenantId)
                    .orderByDesc("created_at")
                    .last("limit 100"));
            if (jobs != null) {
                for (TenantImportJob job : jobs) {
                    if (job == null || !tenantId.equals(job.getTenantId())) {
                        continue;
                    }
                    totalCount++;
                    String status = stringValue(job.getStatus(), "");
                    if ("import_success".equals(status)) {
                        successCount++;
                    } else if ("partial_success".equals(status)) {
                        partialCount++;
                    } else if ("import_failed".equals(status) || "preview_failed".equals(status)) {
                        failedCount++;
                    }
                }
            }
        }
        return row(
                "totalCount", totalCount,
                "successCount", successCount,
                "partialCount", partialCount,
                "failedCount", failedCount
        );
    }

    /**
     * 根据导入摘要生成阻塞或警告，不复制导入文件名和错误详情。
     */
    private void collectImportSignals(Map<String, Object> importSummary,
                                      List<Map<String, Object>> blockingItems,
                                      List<Map<String, Object>> warningItems) {
        int totalCount = intValue(importSummary.get("totalCount"));
        int failedCount = intValue(importSummary.get("failedCount"));
        int partialCount = intValue(importSummary.get("partialCount"));
        if (failedCount > 0) {
            addUniqueItem(blockingItems, "data_import", "blocked",
                    "存在失败导入任务", "处理导入错误或完成批次回滚后重新检查");
        } else if (partialCount > 0) {
            addUniqueItem(warningItems, "data_import", "warning",
                    "存在部分成功导入任务", "复核部分成功批次的错误报告和补录计划");
        } else if (totalCount == 0) {
            addUniqueItem(warningItems, "data_import", "warning",
                    "暂无导入任务记录", "确认试点租户是否无需历史数据导入");
        }
    }

    /**
     * 汇总系统健康，只保留整体等级和模块等级，不保留 errorSummary、路径或连接串。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> systemHealthSummary() {
        PlatformSystemHealthService service = systemHealthService();
        if (service == null) {
            return row("overallLevel", "关注", "modules", new ArrayList<Map<String, Object>>());
        }
        Map<String, Object> health = service.systemHealth();
        String overallLevel = stringValue(health.get("overallLevel"), "关注");
        List<Map<String, Object>> modules = new ArrayList<>();
        Object itemsValue = health.get("items");
        if (itemsValue instanceof List) {
            for (Object itemValue : (List<?>) itemsValue) {
                if (!(itemValue instanceof Map)) {
                    continue;
                }
                Map<String, Object> item = (Map<String, Object>) itemValue;
                modules.add(row(
                        "module", item.get("module"),
                        "level", item.get("level")
                ));
            }
        }
        return row("overallLevel", overallLevel, "modules", modules);
    }

    /**
     * 将系统健康等级转成发布前检查信号，异常阻塞，关注警告。
     */
    private void collectHealthSignals(Map<String, Object> healthSummary,
                                      List<Map<String, Object>> blockingItems,
                                      List<Map<String, Object>> warningItems) {
        String level = stringValue(healthSummary.get("overallLevel"), "关注");
        if ("异常".equals(level)) {
            addUniqueItem(blockingItems, "system_health", "blocked",
                    "系统健康检查存在异常", "处理系统健康异常后重新刷新检查");
        } else if ("关注".equals(level)) {
            addUniqueItem(warningItems, "system_health", "warning",
                    "系统健康检查存在关注项", "确认关注项不影响试点核心流程");
        }
    }

    /**
     * 汇总安全运维异常事件，只保留活动事件数量和最高等级，不返回异常摘要。
     */
    private Map<String, Object> opsEventSummary(String actorRoleScope, String actorRoleCode, Long tenantId) {
        PlatformOpsEventService service = opsEventService();
        long activeCount = 0L;
        long criticalCount = 0L;
        String level = "normal";
        if (service != null) {
            List<Map<String, Object>> rows = service.eventSummaryRows(actorRoleScope, actorRoleCode);
            if (rows != null) {
                for (Map<String, Object> row : rows) {
                    if (!tenantId.equals(longObject(row.get("tenantId")))) {
                        continue;
                    }
                    long eventCount = longValue(row.get("eventCount"));
                    activeCount += eventCount;
                    String severity = stringValue(row.get("severity"), "warning");
                    if ("critical".equals(severity)) {
                        criticalCount += eventCount;
                        level = "critical";
                    } else if (!"critical".equals(level)) {
                        level = "warning";
                    }
                }
            }
        }
        return row(
                "securityOpsLevel", level,
                "activeOpsEventCount", activeCount,
                "criticalOpsEventCount", criticalCount
        );
    }

    /**
     * 根据安全运维摘要生成阻塞或警告，严重活动事件会阻塞试点准入。
     */
    private void collectOpsEventSignals(Map<String, Object> opsSummary,
                                        List<Map<String, Object>> blockingItems,
                                        List<Map<String, Object>> warningItems) {
        String level = stringValue(opsSummary.get("securityOpsLevel"), "normal");
        long activeCount = longValue(opsSummary.get("activeOpsEventCount"));
        if ("critical".equals(level)) {
            addUniqueItem(blockingItems, "security_ops", "blocked",
                    "存在严重未关闭异常事件", "优先处理严重安全运维事件");
        } else if (activeCount > 0L) {
            addUniqueItem(warningItems, "security_ops", "warning",
                    "存在未关闭异常事件", "跟进异常事件并确认处置进展");
        }
    }

    /**
     * 汇总容量限额摘要，只复制容量等级和指标等级，不返回客户、附件或导出明细。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> capacitySummary(String actorRoleScope, String actorRoleCode, Long tenantId) {
        PlatformOpsCapacityService service = capacityService();
        if (service == null) {
            return row("capacityLevel", "normal", "metricLevels", new LinkedHashMap<String, Object>());
        }
        List<Map<String, Object>> rows = service.capacityRows(actorRoleScope, actorRoleCode);
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                if (!tenantId.equals(longObject(row.get("tenantId")))) {
                    continue;
                }
                Map<String, Object> metricLevels = row.get("metricLevels") instanceof Map
                        ? new LinkedHashMap<>((Map<String, Object>) row.get("metricLevels"))
                        : new LinkedHashMap<String, Object>();
                return row(
                        "capacityLevel", stringValue(row.get("capacityLevel"), "normal"),
                        "metricLevels", metricLevels
                );
            }
        }
        return row("capacityLevel", "normal", "metricLevels", new LinkedHashMap<String, Object>());
    }

    /**
     * 根据容量等级生成发布前检查信号，异常阻塞，关注警告。
     */
    private void collectCapacitySignals(Map<String, Object> capacitySummary,
                                        List<Map<String, Object>> blockingItems,
                                        List<Map<String, Object>> warningItems) {
        String level = stringValue(capacitySummary.get("capacityLevel"), "normal");
        if ("abnormal".equals(level)) {
            addUniqueItem(blockingItems, "capacity_limit", "blocked",
                    "容量或限额存在异常", "处理容量异常或调整租户限额");
        } else if ("attention".equals(level)) {
            addUniqueItem(warningItems, "capacity_limit", "warning",
                    "容量或限额需要关注", "确认容量趋势并跟进未关闭容量事件");
        }
    }

    /**
     * 汇总关键权限分配情况，只返回已分配数量和是否完整。
     */
    private Map<String, Object> keyPermissionSummary() {
        RolePermissionMapper mapper = rolePermissionMapper();
        long assignedCount = mapper == null ? 0L : longValue(mapper.selectCount(new QueryWrapper<RolePermission>()
                .eq("role_scope", "tenant")
                .in("permission_code", REQUIRED_TENANT_PERMISSIONS)));
        return row(
                "status", assignedCount >= REQUIRED_TENANT_PERMISSIONS.size() ? "complete" : "incomplete",
                "assignedCount", assignedCount
        );
    }

    /**
     * 关键权限缺失会进入警告项，避免试点期间核心入口不可用。
     */
    private void collectPermissionSignals(Map<String, Object> keyPermissionSummary,
                                          List<Map<String, Object>> warningItems) {
        if (!"complete".equals(keyPermissionSummary.get("status"))) {
            addUniqueItem(warningItems, "permission_assignment", "warning",
                    "关键租户权限未完整分配", "核对成员、客户和商机等核心权限配置");
        }
    }

    /**
     * 将交付准备度建议加入总建议，建议内容来自平台摘要，不包含配置值。
     */
    private void collectDeliverySuggestions(Object suggestionsValue, List<String> suggestedActions) {
        if (!(suggestionsValue instanceof List)) {
            return;
        }
        for (Object suggestion : (List<?>) suggestionsValue) {
            String text = optionalString(suggestion);
            if (text != null && !suggestedActions.contains(text)) {
                suggestedActions.add(text);
            }
        }
    }

    /**
     * 按阻塞/警告集合生成最终准入结论。
     */
    private String readinessStatus(List<Map<String, Object>> blockingItems,
                                   List<Map<String, Object>> warningItems) {
        if (!blockingItems.isEmpty()) {
            return "blocked";
        }
        return warningItems.isEmpty() ? "ready" : "warning";
    }

    /**
     * 根据最终结论追加建议动作，保证调用方即使没有单项建议也有明确处理方向。
     */
    private void appendDecisionActions(boolean canEnterPilot, List<Map<String, Object>> blockingItems,
                                       List<Map<String, Object>> warningItems, List<String> suggestedActions) {
        if (!blockingItems.isEmpty()) {
            addSuggestedAction(suggestedActions, "处理阻塞门禁项后再进入试点");
        }
        if (!warningItems.isEmpty()) {
            addSuggestedAction(suggestedActions, "处理或确认警告项并记录试点准入依据");
        }
        if (canEnterPilot) {
            addSuggestedAction(suggestedActions, "可进入准商业试点");
        }
    }

    /**
     * 追加去重建议动作。
     */
    private void addSuggestedAction(List<String> actions, String action) {
        if (!actions.contains(action)) {
            actions.add(action);
        }
    }

    /**
     * 添加去重后的阻塞或警告项，避免同一门禁项被多个来源重复计数。
     */
    private void addUniqueItem(List<Map<String, Object>> items, String item, String status,
                               String reason, String suggestedAction) {
        for (Map<String, Object> existing : items) {
            if (item.equals(existing.get("item"))) {
                return;
            }
        }
        items.add(row(
                "item", item,
                "status", status,
                "reason", reason,
                "suggestedAction", suggestedAction
        ));
    }

    /**
     * 构造门禁状态计数 Map，固定状态顺序便于快照比对。
     */
    private Map<String, Integer> gateStatusCounts() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : GATE_STATUSES) {
            counts.put(status, 0);
        }
        return counts;
    }

    /**
     * 读取平台交付准备度摘要，缺少交付服务时返回空摘要并由聚合逻辑按未知状态处理。
     */
    private Map<String, Object> deliveryReadiness(String actorRoleScope, String actorRoleCode, Long tenantId) {
        PlatformTenantDeliveryService service = deliveryService();
        if (service == null) {
            return new LinkedHashMap<>();
        }
        return service.deliveryReadinessSummary(actorRoleScope, actorRoleCode, tenantId);
    }

    /**
     * 读取当前租户交付状态，缺失时按待初始化展示。
     */
    private String currentDeliveryStatus(Long tenantId) {
        PlatformTenantDeliveryStatusMapper mapper = deliveryStatusMapper();
        if (mapper == null) {
            return "pending_initialization";
        }
        PlatformTenantDeliveryStatus status = mapper.selectOne(new QueryWrapper<PlatformTenantDeliveryStatus>()
                .eq("tenant_id", tenantId));
        return status == null ? "pending_initialization" : stringValue(status.getDeliveryStatus(),
                "pending_initialization");
    }

    /**
     * 将聚合摘要序列化为快照 JSON，摘要本身已经完成敏感字段裁剪。
     */
    private String summaryJson(Map<String, Object> summary) {
        try {
            return JSON_MAPPER.writeValueAsString(summary);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("发布前检查快照序列化失败", ex);
        }
    }

    /**
     * 将摘要中的列表字段转换为门禁项列表，便于快照记录数量。
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> itemList(Object value) {
        if (value instanceof List) {
            return (List<Map<String, Object>>) value;
        }
        return new ArrayList<>();
    }

    /**
     * 将对象读取为字符串，空值使用默认值。
     */
    private String stringValue(Object value, String defaultValue) {
        String text = optionalString(value);
        return text == null ? defaultValue : text;
    }

    /**
     * 将对象读取为整数，非数字按 0 处理。
     */
    private int intValue(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        String text = optionalString(value);
        if (text == null) {
            return 0;
        }
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    /**
     * 将对象读取为长整型，非数字按 0 处理。
     */
    private long longValue(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        String text = optionalString(value);
        if (text == null) {
            return 0L;
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    /**
     * 将对象读取为 Long，无法解析时返回 null 用于租户过滤。
     */
    private Long longObject(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 将门禁状态标记为通过、警告或阻塞，阻塞状态必须保留阻塞原因。
     */
    private void markChecked(Long actorUserId, PilotReleaseGate gate, String status, Map<String, Object> body) {
        String blockReason = null;
        if ("blocked".equals(status)) {
            blockReason = requiredText(firstPresent(body, "blockReason", "reason"), "阻塞原因不能为空");
        }
        String passRemark = optionalLimitedText(firstPresent(body, "passRemark", "remark"));
        gate.markStatus(status, actorUserId, blockReason, passRemark);
    }

    /**
     * 将门禁状态标记为豁免，豁免必须有原因、审批人和未来有效期。
     */
    private void markWaived(Long actorUserId, PilotReleaseGate gate, Map<String, Object> body) {
        String waiverReason = requiredText(firstPresent(body, "waiverReason", "reason"), "豁免原因不能为空");
        Long approvedBy = requiredLong(firstPresent(body, "waiverApprovedByUserId", "approvedByUserId"),
                "豁免审批人不能为空");
        LocalDateTime validUntil = requiredFutureTime(firstPresent(body, "waiverValidUntil", "validUntil"),
                "豁免有效期不能为空");
        String passRemark = optionalLimitedText(firstPresent(body, "passRemark", "remark"));
        gate.markWaived(actorUserId, waiverReason, approvedBy, validUntil, passRemark);
    }

    /**
     * 读取当前租户全部门禁项并按数据库返回顺序保留，查询接口不自动补写数据。
     */
    private List<PilotReleaseGate> currentGateRows(PilotReleaseGateMapper gateMapper, Long tenantId) {
        List<PilotReleaseGate> gates = gateMapper.selectList(new QueryWrapper<PilotReleaseGate>()
                .eq("tenant_id", tenantId)
                .orderByAsc("id"));
        return gates == null ? new ArrayList<>() : gates;
    }

    /**
     * 读取当前租户已有门禁项，按门禁项编码索引，便于初始化时只补缺失项。
     */
    private Map<String, PilotReleaseGate> currentGateMap(PilotReleaseGateMapper gateMapper, Long tenantId) {
        Map<String, PilotReleaseGate> byItem = new LinkedHashMap<>();
        List<PilotReleaseGate> gates = gateMapper.selectList(new QueryWrapper<PilotReleaseGate>()
                .eq("tenant_id", tenantId));
        if (gates == null) {
            return byItem;
        }
        for (PilotReleaseGate gate : gates) {
            if (gate != null && GATE_ITEMS.contains(gate.getGateItem())) {
                byItem.put(gate.getGateItem(), gate);
            }
        }
        return byItem;
    }

    /**
     * 查询并校验门禁记录必须属于当前租户，防止平台请求用其他租户门禁编号越权放行。
     */
    private PilotReleaseGate requireTenantGate(PilotReleaseGateMapper gateMapper, Long tenantId, Long gateId) {
        if (gateId == null) {
            throw new IllegalArgumentException("门禁ID不能为空");
        }
        PilotReleaseGate gate = gateMapper.selectById(gateId);
        if (gate == null) {
            throw new IllegalArgumentException("门禁记录不存在");
        }
        if (!tenantId.equals(gate.getTenantId())) {
            throw new AccessDeniedException("无权操作其他租户的试点发布门禁");
        }
        if (!GATE_ITEMS.contains(gate.getGateItem())) {
            throw new IllegalArgumentException("门禁项不合法");
        }
        return gate;
    }

    /**
     * 校验调用者必须来自平台后台，并具备平台租户管理权限。
     */
    private void requirePlatformTenantManagePermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("当前角色无权访问试点发布门禁");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), "platform.tenant.manage");
    }

    /**
     * 查询并校验目标租户存在，门禁记录必须绑定真实企业租户。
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
     * 校验门禁状态枚举，避免任意文本污染试点发布准入判断。
     */
    private String normalizeStatus(Object value) {
        String status = requiredText(value, "门禁状态不能为空");
        if (!GATE_STATUSES.contains(status)) {
            throw new IllegalArgumentException("门禁状态不合法");
        }
        return status;
    }

    /**
     * 读取必填文本并限制长度，适配门禁备注和原因字段。
     */
    private String requiredText(Object value, String message) {
        String text = optionalLimitedText(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 读取可选文本并限制最大长度，避免备注字段超出数据库定义。
     */
    private String optionalLimitedText(Object value) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        if (text.length() > 500) {
            throw new IllegalArgumentException("门禁备注或原因不能超过500个字符");
        }
        return text;
    }

    /**
     * 读取必填用户编号，豁免审批人必须可追溯到平台用户。
     */
    private Long requiredLong(Object value, String message) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取必填未来时间，过期豁免不能支撑试点准入判断。
     */
    private LocalDateTime requiredFutureTime(Object value, String message) {
        LocalDateTime time = parseTime(value, message);
        if (!time.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("豁免有效期必须晚于当前时间");
        }
        return time;
    }

    /**
     * 将请求时间解析为 LocalDateTime，兼容前端传入的 ISO 字符串或空格分隔字符串。
     */
    private LocalDateTime parseTime(Object value, String message) {
        if (value instanceof LocalDateTime) {
            return (LocalDateTime) value;
        }
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        try {
            return LocalDateTime.parse(text.replace(" ", "T"));
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("豁免有效期格式不正确");
        }
    }

    /**
     * 从请求体中读取第一个存在的字段，兼容前端字段命名调整。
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
     * 将空白文本规整为空值，避免权限和状态字段出现空字符串。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 写入平台门禁审计，详情明确该动作不触发真实生产发布。
     */
    private void writeGateAudit(Long actorUserId, Long tenantId, String action, String detail) {
        platformAuditWriter.write(actorUserId, action, "平台租户 " + tenantId + " " + detail);
    }

    /**
     * 获取租户 Mapper，门禁必须绑定真实企业租户。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            throw new IllegalStateException("租户查询组件不可用");
        }
        return tenantMapper;
    }

    /**
     * 获取试点发布门禁 Mapper，状态流转必须真实写入门禁表。
     */
    private PilotReleaseGateMapper requireGateMapper() {
        PilotReleaseGateMapper mapper = gateMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("试点发布门禁组件不可用");
        }
        return mapper;
    }

    /**
     * 获取发布前检查快照 Mapper，手动刷新必须真实落库形成可追溯记录。
     */
    private PilotReleaseReadinessSnapshotMapper requireReadinessSnapshotMapper() {
        PilotReleaseReadinessSnapshotMapper mapper = readinessSnapshotMapperProvider == null
                ? null : readinessSnapshotMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("发布前检查快照组件不可用");
        }
        return mapper;
    }

    private PlatformTenantDeliveryStatusMapper deliveryStatusMapper() {
        return deliveryStatusMapperProvider == null ? null : deliveryStatusMapperProvider.getIfAvailable();
    }

    private TenantImportJobMapper importJobMapper() {
        return importJobMapperProvider == null ? null : importJobMapperProvider.getIfAvailable();
    }

    private RolePermissionMapper rolePermissionMapper() {
        return rolePermissionMapperProvider == null ? null : rolePermissionMapperProvider.getIfAvailable();
    }

    private PlatformTenantDeliveryService deliveryService() {
        return deliveryServiceProvider == null ? null : deliveryServiceProvider.getIfAvailable();
    }

    private PlatformSystemHealthService systemHealthService() {
        return systemHealthServiceProvider == null ? null : systemHealthServiceProvider.getIfAvailable();
    }

    private PlatformOpsEventService opsEventService() {
        return opsEventServiceProvider == null ? null : opsEventServiceProvider.getIfAvailable();
    }

    private PlatformOpsCapacityService capacityService() {
        return capacityServiceProvider == null ? null : capacityServiceProvider.getIfAvailable();
    }

    /**
     * 将门禁模型列表转换为接口返回行。
     */
    private List<Map<String, Object>> gateRows(List<PilotReleaseGate> gates) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (gates == null) {
            return rows;
        }
        for (PilotReleaseGate gate : gates) {
            rows.add(gateRow(gate));
        }
        return rows;
    }

    /**
     * 将门禁模型转换为平台只读字段，避免上层直接依赖数据库模型。
     */
    private Map<String, Object> gateRow(PilotReleaseGate gate) {
        return row(
                "id", gate.getId(),
                "tenantId", gate.getTenantId(),
                "gateItem", gate.getGateItem(),
                "status", gate.getStatus(),
                "checkedByUserId", gate.getCheckedByUserId(),
                "checkedAt", gate.getCheckedAt(),
                "blockReason", gate.getBlockReason(),
                "passRemark", gate.getPassRemark(),
                "waiverReason", gate.getWaiverReason(),
                "waiverApprovedByUserId", gate.getWaiverApprovedByUserId(),
                "waiverValidUntil", gate.getWaiverValidUntil(),
                "createdAt", gate.getCreatedAt(),
                "updatedAt", gate.getUpdatedAt()
        );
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
