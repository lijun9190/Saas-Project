package com.aicode.saas.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 试点发布工作台服务，聚合试点租户、发布门禁、当前版本和最近升级记录给平台运营查看。
 */
@Service
public class PilotReleaseWorkbenchService {
    private final ObjectProvider<PlatformTenantDeliveryService> deliveryServiceProvider;
    private final ObjectProvider<PilotReleaseGateService> gateServiceProvider;
    private final ObjectProvider<PilotReleaseVersionService> versionServiceProvider;

    /**
     * 注入工作台聚合依赖，所有来源都只读取平台可见的运营聚合字段。
     */
    public PilotReleaseWorkbenchService(ObjectProvider<PlatformTenantDeliveryService> deliveryServiceProvider,
                                        ObjectProvider<PilotReleaseGateService> gateServiceProvider,
                                        ObjectProvider<PilotReleaseVersionService> versionServiceProvider) {
        this.deliveryServiceProvider = deliveryServiceProvider;
        this.gateServiceProvider = gateServiceProvider;
        this.versionServiceProvider = versionServiceProvider;
    }

    /**
     * 查询试点发布工作台列表，支持按门禁状态、版本号、运营负责人和试点状态筛选。
     */
    public List<Map<String, Object>> workbenchRows(String actorRoleScope, String actorRoleCode,
                                                   String gateStatus, String versionNo, Long operatorUserId,
                                                   String pilotStatus) {
        requirePlatformScope(actorRoleScope);
        List<Map<String, Object>> deliveryRows = requireDeliveryService().deliveryWorkbenchRows(actorRoleScope,
                actorRoleCode, null, null, null, null, operatorUserId);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> deliveryRow : safeRows(deliveryRows)) {
            Long tenantId = longObject(deliveryRow.get("tenantId"));
            if (tenantId == null) {
                continue;
            }
            Map<String, Object> readiness = requireGateService().releaseReadinessSummary(actorRoleScope,
                    actorRoleCode, tenantId);
            Map<String, Object> version = requireVersionService().tenantVersionSummary(actorRoleScope,
                    actorRoleCode, tenantId);
            Map<String, Object> row = workbenchRow(deliveryRow, readiness, version);
            if (!matches(gateStatus, row.get("readinessStatus"))
                    || !matches(versionNo, row.get("currentVersionNo"))
                    || !matches(pilotStatus, row.get("pilotStatus"))) {
                continue;
            }
            rows.add(row);
        }
        return rows;
    }

    /**
     * 合并单租户交付、准入和版本摘要，避免工作台返回客户、合同、附件等业务明细。
     */
    private Map<String, Object> workbenchRow(Map<String, Object> deliveryRow, Map<String, Object> readiness,
                                             Map<String, Object> version) {
        Long tenantId = longObject(deliveryRow.get("tenantId"));
        String readinessStatus = stringValue(readiness.get("readinessStatus"), "unchecked");
        String currentVersionNo = optionalString(version.get("currentVersionNo"));
        String pilotStatus = pilotStatus(deliveryRow, readinessStatus, currentVersionNo);
        return row(
                "tenantId", tenantId,
                "tenantName", firstPresent(deliveryRow, "tenantName", "name"),
                "pilotStatus", pilotStatus,
                "readinessStatus", readinessStatus,
                "deliveryStatus", deliveryRow.get("deliveryStatus"),
                "currentVersionNo", currentVersionNo,
                "lastUpgradedAt", version.get("lastUpgradedAt"),
                "operatorUserId", firstPresent(deliveryRow, "operatorUserId", "changedByUserId"),
                "blockingItems", listValue(readiness.get("blockingItems")),
                "warningItems", listValue(readiness.get("warningItems")),
                "recentUpgrades", listValue(version.get("recentUpgrades")),
                "checkedAt", readiness.get("checkedAt")
        );
    }

    /**
     * 根据准入结论、交付状态和当前版本推导试点状态，供页面筛选和运营判断。
     */
    private String pilotStatus(Map<String, Object> deliveryRow, String readinessStatus, String currentVersionNo) {
        String existing = optionalString(deliveryRow.get("pilotStatus"));
        if (existing != null) {
            return existing;
        }
        if ("blocked".equals(readinessStatus)) {
            return "blocked";
        }
        if ("ready".equals(readinessStatus) && currentVersionNo != null) {
            return "trial";
        }
        return "pending_gate";
    }

    /**
     * 校验调用者必须来自平台后台，避免租户侧读取跨租户试点状态。
     */
    private void requirePlatformScope(String actorRoleScope) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("当前角色无权访问试点发布工作台");
        }
    }

    /**
     * 判断筛选值是否匹配，空筛选视为全部匹配。
     */
    private boolean matches(String filter, Object value) {
        String text = optionalString(filter);
        if (text == null) {
            return true;
        }
        return text.equals(optionalString(value));
    }

    /**
     * 将对象读取为 Long，无法解析时返回 null 用于跳过异常聚合行。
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
     * 从行中读取第一个存在的字段，兼容不同平台队列字段命名。
     */
    private Object firstPresent(Map<String, Object> row, String... keys) {
        if (row == null || keys == null) {
            return null;
        }
        for (String key : keys) {
            if (row.containsKey(key)) {
                return row.get(key);
            }
        }
        return null;
    }

    /**
     * 将对象读取为字符串，空值使用默认值。
     */
    private String stringValue(Object value, String defaultValue) {
        String text = optionalString(value);
        return text == null ? defaultValue : text;
    }

    /**
     * 将空白文本规整为空值，避免筛选参数出现空字符串。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 将对象规整为列表，非列表按空列表处理。
     */
    private List<?> listValue(Object value) {
        return value instanceof List ? (List<?>) value : new ArrayList<>();
    }

    /**
     * 对外部服务返回列表做空值兜底，避免聚合过程空指针。
     */
    private List<Map<String, Object>> safeRows(List<Map<String, Object>> rows) {
        return rows == null ? new ArrayList<>() : rows;
    }

    /**
     * 获取租户交付服务，试点队列以平台交付租户为基础。
     */
    private PlatformTenantDeliveryService requireDeliveryService() {
        PlatformTenantDeliveryService service = deliveryServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("租户交付服务不可用");
        }
        return service;
    }

    /**
     * 获取发布门禁服务，用于读取发布前准入摘要。
     */
    private PilotReleaseGateService requireGateService() {
        PilotReleaseGateService service = gateServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("试点发布门禁服务不可用");
        }
        return service;
    }

    /**
     * 获取版本发布服务，用于读取租户当前版本和最近升级记录。
     */
    private PilotReleaseVersionService requireVersionService() {
        PilotReleaseVersionService service = versionServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("试点版本发布服务不可用");
        }
        return service;
    }

    /**
     * 构造保持插入顺序的返回行，便于前端稳定展示字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
