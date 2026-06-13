package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.TenantContext;
import com.aicode.saas.security.TenantRequestGuard;
import com.aicode.saas.service.TenantSalesAutomationScanService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 租户销售自动化控制器，提供与查询接口分离的显式风险扫描命令。
 */
@RestController
@RequestMapping("/api/tenant/crm/automation")
public class TenantSalesAutomationController {
    private final TenantRequestGuard tenantRequestGuard;
    private final TenantSalesAutomationScanService scanService;

    /**
     * 注入租户守卫和风险扫描服务，命令入口由后端统一校验租户状态与权限。
     */
    public TenantSalesAutomationController(TenantRequestGuard tenantRequestGuard,
                                           TenantSalesAutomationScanService scanService) {
        this.tenantRequestGuard = tenantRequestGuard;
        this.scanService = scanService;
    }

    /**
     * 显式扫描销售风险并触发自动化，销售工作台 GET 不再承担任何写入职责。
     */
    @PostMapping("/scan-sales-risks")
    public ApiResponse<Map<String, Object>> scanSalesRisks(Authentication authentication) {
        TenantContext context = tenantRequestGuard.requireActiveTenant(authentication);
        tenantRequestGuard.requirePermission(context, "crm.opportunity.manage");
        return ApiResponse.success(scanService.scan(context.getTenantId(), context.getUserId()));
    }
}
