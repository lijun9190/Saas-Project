package com.aicode.saas.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 按钮权限组合服务，负责将 RBAC 动作权限和正式商用功能权益合并为前端可读摘要。
 */
@Service
public class ButtonPermissionService {
    private final RbacPermissionService rbacPermissionService;
    private final CommercialEntitlementService commercialEntitlementService;

    /**
     * 注入 RBAC 和商业权益服务，按钮展示必须同时满足角色授权和套餐开通。
     */
    @Autowired
    public ButtonPermissionService(RbacPermissionService rbacPermissionService,
                                   CommercialEntitlementService commercialEntitlementService) {
        this.rbacPermissionService = rbacPermissionService;
        this.commercialEntitlementService = commercialEntitlementService;
    }

    /**
     * 生成当前租户权限摘要，先取 RBAC 结果，再按当前套餐功能权益过滤受控按钮。
     */
    public Map<String, Object> currentTenantPermissions(Long tenantId, String roleCode) {
        Map<String, Object> rbacSummary = rbacPermissionService.currentPermissions("tenant", roleCode);
        Map<String, Object> data = new LinkedHashMap<>(rbacSummary);
        Map<String, Object> commercialSummary = commercialEntitlementService.tenantFeatureEntitlements(tenantId);
        data.put("commercialEntitlements", commercialSummary);
        data.put("buttonPermissions", filterButtonPermissions(rbacSummary.get("buttonPermissions"), commercialSummary));
        return data;
    }

    /**
     * 按功能权益过滤按钮分组，未绑定商业权益的按钮继续只受 RBAC 控制。
     */
    @SuppressWarnings("unchecked")
    private Map<String, List<String>> filterButtonPermissions(Object buttonPermissions,
                                                              Map<String, Object> commercialSummary) {
        Map<String, List<String>> filtered = new LinkedHashMap<>();
        if (!(buttonPermissions instanceof Map)) {
            return filtered;
        }
        Map<String, Object> groups = (Map<String, Object>) buttonPermissions;
        for (Map.Entry<String, Object> entry : groups.entrySet()) {
            if (!(entry.getValue() instanceof List)) {
                continue;
            }
            List<String> buttons = new ArrayList<>();
            for (Object button : (List<?>) entry.getValue()) {
                String buttonCode = String.valueOf(button);
                if (isButtonAllowedByCommercialEntitlement(buttonCode, commercialSummary)) {
                    buttons.add(buttonCode);
                }
            }
            if (!buttons.isEmpty()) {
                filtered.put(entry.getKey(), buttons);
            }
        }
        return filtered;
    }

    /**
     * 判断单个按钮是否满足商业功能权益，未配置功能映射的按钮默认放行。
     */
    @SuppressWarnings("unchecked")
    private boolean isButtonAllowedByCommercialEntitlement(String buttonCode, Map<String, Object> commercialSummary) {
        String featureCode = CommercialFeatureEntitlements.featureForButton(buttonCode);
        if (featureCode.isEmpty()) {
            return true;
        }
        Object enabledCodes = commercialSummary == null ? null : commercialSummary.get("enabledFeatureCodes");
        if (enabledCodes instanceof List) {
            return ((List<?>) enabledCodes).contains(featureCode);
        }
        Object features = commercialSummary == null ? null : commercialSummary.get("features");
        if (features instanceof Map) {
            Object row = ((Map<String, Object>) features).get(featureCode);
            if (row instanceof Map) {
                return Boolean.TRUE.equals(((Map<?, ?>) row).get("enabled"));
            }
        }
        return false;
    }
}
