package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.TenantContext;
import com.aicode.saas.security.TenantRequestGuard;
import com.aicode.saas.service.TenantCustomerGroupReportService;
import com.aicode.saas.service.TenantFunnelReportService;
import com.aicode.saas.service.TenantGoalVarianceReportService;
import com.aicode.saas.service.TenantPivotReportService;
import com.aicode.saas.service.TenantReportCenterService;
import com.aicode.saas.service.TenantReportExportAuditService;
import com.aicode.saas.service.TenantReportExportService;
import com.aicode.saas.service.TenantReportFilterService;
import com.aicode.saas.service.TenantReportMetricService;
import com.aicode.saas.service.TenantReportSnapshotService;
import com.aicode.saas.service.TenantReportViewService;
import com.aicode.saas.service.TenantSalesTrendReportService;
import com.aicode.saas.service.TenantTeamReportService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户报表控制器，集中承接报表筛选、查询、视图、指标、快照、钻取和导出入口。
 */
@RestController
@RequestMapping("/api/tenant/crm")
public class TenantReportController {
    private final TenantRequestGuard tenantRequestGuard;
    private final TenantReportFilterService reportFilterService;
    private final TenantReportCenterService reportCenterService;
    private final TenantReportViewService reportViewService;
    private final TenantReportMetricService reportMetricService;
    private final TenantPivotReportService pivotReportService;
    private final TenantReportSnapshotService reportSnapshotService;
    private final TenantGoalVarianceReportService goalVarianceReportService;
    private final TenantFunnelReportService funnelReportService;
    private final TenantSalesTrendReportService salesTrendReportService;
    private final TenantTeamReportService teamReportService;
    private final TenantCustomerGroupReportService customerGroupReportService;
    private final TenantReportExportService reportExportService;
    private final TenantReportExportAuditService reportExportAuditService;

    /**
     * 强制注入报表域全部生产依赖，任一核心组件缺失时应用在启动阶段明确失败。
     */
    @Autowired
    public TenantReportController(TenantRequestGuard tenantRequestGuard,
                                  TenantReportFilterService reportFilterService,
                                  TenantReportCenterService reportCenterService,
                                  TenantReportViewService reportViewService,
                                  TenantReportMetricService reportMetricService,
                                  TenantPivotReportService pivotReportService,
                                  TenantReportSnapshotService reportSnapshotService,
                                  TenantGoalVarianceReportService goalVarianceReportService,
                                  TenantFunnelReportService funnelReportService,
                                  TenantSalesTrendReportService salesTrendReportService,
                                  TenantTeamReportService teamReportService,
                                  TenantCustomerGroupReportService customerGroupReportService,
                                  TenantReportExportService reportExportService,
                                  TenantReportExportAuditService reportExportAuditService) {
        this.tenantRequestGuard = tenantRequestGuard;
        this.reportFilterService = reportFilterService;
        this.reportCenterService = reportCenterService;
        this.reportViewService = reportViewService;
        this.reportMetricService = reportMetricService;
        this.pivotReportService = pivotReportService;
        this.reportSnapshotService = reportSnapshotService;
        this.goalVarianceReportService = goalVarianceReportService;
        this.funnelReportService = funnelReportService;
        this.salesTrendReportService = salesTrendReportService;
        this.teamReportService = teamReportService;
        this.customerGroupReportService = customerGroupReportService;
        this.reportExportService = reportExportService;
        this.reportExportAuditService = reportExportAuditService;
    }

    /**
     * 规范化报表筛选条件，租户和角色范围只取自登录态。
     */
    @GetMapping("/reports/filters")
    public ApiResponse<Map<String, Object>> reportFilters(Authentication authentication,
                                                         @RequestParam Map<String, Object> params) {
        TenantContext context = context(authentication);
        return ApiResponse.success(reportFilterService.normalizeFilters(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), params));
    }

    /**
     * 查询报表中心统一数据，报表类型和动态字段由服务层白名单校验。
     */
    @GetMapping("/reports/center/{reportType}")
    public ApiResponse<Map<String, Object>> reportCenter(Authentication authentication,
                                                         @PathVariable String reportType,
                                                         @RequestParam Map<String, Object> params) {
        TenantContext context = context(authentication);
        return ApiResponse.success(reportCenterService.queryReport(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), reportType, params));
    }

    /**
     * 查询报表钻取明细，金额权限与数据范围继续由服务层处理。
     */
    @GetMapping("/reports/center/{reportType}/drill")
    public ApiResponse<Map<String, Object>> reportDrillDetail(Authentication authentication,
                                                             @PathVariable String reportType,
                                                             @RequestParam Map<String, Object> params) {
        TenantContext context = context(authentication);
        return ApiResponse.success(reportCenterService.drillDetail(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), reportType, params));
    }

    /**
     * 查询当前用户可见的个人和团队共享报表视图。
     */
    @GetMapping("/reports/views")
    public ApiResponse<List<Map<String, Object>>> reportViews(Authentication authentication) {
        TenantContext context = context(authentication);
        return ApiResponse.success(reportViewService.views(context.getTenantId(), context.getUserId()));
    }

    /**
     * 保存报表视图，维护权限沿用原机会管理权限码。
     */
    @PostMapping("/reports/views")
    public ApiResponse<Map<String, Object>> saveReportView(Authentication authentication,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "crm.opportunity.manage");
        return ApiResponse.success(reportViewService.saveView(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 更新报表视图，服务层校验创建人和共享范围。
     */
    @PatchMapping("/reports/views/{viewId}")
    public ApiResponse<Map<String, Object>> updateReportView(Authentication authentication,
                                                             @PathVariable Long viewId,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        return ApiResponse.success(reportViewService.updateView(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), viewId, body));
    }

    /**
     * 查询单个报表视图详情。
     */
    @GetMapping("/reports/views/{viewId}")
    public ApiResponse<Map<String, Object>> reportViewDetail(Authentication authentication,
                                                             @PathVariable Long viewId) {
        TenantContext context = context(authentication);
        return ApiResponse.success(reportViewService.viewDetail(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), viewId));
    }

    /**
     * 将可见报表视图设为当前用户默认视图。
     */
    @PostMapping("/reports/views/{viewId}/default")
    public ApiResponse<Map<String, Object>> setDefaultReportView(Authentication authentication,
                                                                 @PathVariable Long viewId) {
        TenantContext context = context(authentication);
        return ApiResponse.success(reportViewService.setDefaultView(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), viewId));
    }

    /**
     * 复制可见报表视图给当前用户。
     */
    @PostMapping("/reports/views/{viewId}/copy")
    public ApiResponse<Map<String, Object>> copyReportView(Authentication authentication,
                                                           @PathVariable Long viewId,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        return ApiResponse.success(reportViewService.copyView(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), viewId, body));
    }

    /**
     * 删除报表视图，删除权限由服务层按创建人和管理角色校验。
     */
    @DeleteMapping("/reports/views/{viewId}")
    public ApiResponse<Map<String, Object>> deleteReportView(Authentication authentication,
                                                             @PathVariable Long viewId) {
        TenantContext context = context(authentication);
        reportViewService.deleteView(context.getTenantId(), context.getUserId(), context.getRoleCode(), viewId);
        return ApiResponse.success(row("deleted", true, "id", viewId));
    }

    /**
     * 查询租户自定义报表指标。
     */
    @GetMapping("/reports/metrics")
    public ApiResponse<List<Map<String, Object>>> reportMetrics(Authentication authentication,
                                                                @RequestParam(required = false) String objectType) {
        TenantContext context = context(authentication);
        return ApiResponse.success(reportMetricService.metrics(context.getTenantId(), objectType));
    }

    /**
     * 保存自定义报表指标，字段白名单由指标服务校验。
     */
    @PostMapping("/reports/metrics")
    public ApiResponse<Map<String, Object>> saveReportMetric(Authentication authentication,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "crm.opportunity.manage");
        return ApiResponse.success(reportMetricService.saveMetric(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 查询交叉分析结果，行列维度由服务端白名单约束。
     */
    @GetMapping("/reports/pivot")
    public ApiResponse<Map<String, Object>> pivotReport(Authentication authentication,
                                                       @RequestParam Map<String, Object> params) {
        TenantContext context = context(authentication);
        return ApiResponse.success(pivotReportService.pivot(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), params));
    }

    /**
     * 查询报表快照列表。
     */
    @GetMapping("/reports/snapshots")
    public ApiResponse<List<Map<String, Object>>> reportSnapshots(Authentication authentication,
                                                                  @RequestParam Map<String, Object> params) {
        TenantContext context = context(authentication);
        return ApiResponse.success(reportSnapshotService.snapshots(context.getTenantId(), params));
    }

    /**
     * 创建报表快照，快照固定保存服务端计算结果。
     */
    @PostMapping("/reports/snapshots")
    public ApiResponse<Map<String, Object>> createReportSnapshot(Authentication authentication,
                                                                 @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "crm.opportunity.manage");
        return ApiResponse.success(reportSnapshotService.createSnapshot(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 查询目标偏差分析摘要。
     */
    @GetMapping("/reports/goal-variance")
    public ApiResponse<Map<String, Object>> goalVarianceReport(Authentication authentication,
                                                              @RequestParam Map<String, Object> params) {
        TenantContext context = context(authentication);
        return ApiResponse.success(goalVarianceReportService.variance(context.getTenantId(), params));
    }

    /**
     * 钻取销售漏斗阶段商机明细。
     */
    @GetMapping("/reports/funnel/stages/{stage}/opportunities")
    public ApiResponse<Map<String, Object>> funnelStageDrillDown(Authentication authentication,
                                                                @PathVariable String stage,
                                                                @RequestParam Map<String, Object> params) {
        TenantContext context = context(authentication);
        return ApiResponse.success(funnelReportService.stageDrillDown(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), stage, params));
    }

    /**
     * 查询销售趋势图表和钻取上下文。
     */
    @GetMapping("/reports/sales-trend")
    public ApiResponse<Map<String, Object>> salesTrendReport(Authentication authentication,
                                                            @RequestParam Map<String, Object> params) {
        TenantContext context = context(authentication);
        return ApiResponse.success(salesTrendReportService.salesTrend(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), params));
    }

    /**
     * 钻取成员业绩明细，普通成员范围由团队报表服务限制。
     */
    @GetMapping("/reports/members/{ownerUserId}")
    public ApiResponse<Map<String, Object>> memberPerformanceDetail(Authentication authentication,
                                                                   @PathVariable Long ownerUserId,
                                                                   @RequestParam Map<String, Object> params) {
        TenantContext context = context(authentication);
        return ApiResponse.success(teamReportService.memberPerformanceDetail(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), ownerUserId, params));
    }

    /**
     * 查询集团客户维度经营汇总。
     */
    @GetMapping("/reports/customer-groups/{customerId}")
    public ApiResponse<Map<String, Object>> customerGroupReport(Authentication authentication,
                                                               @PathVariable Long customerId) {
        TenantContext context = context(authentication);
        return ApiResponse.success(customerGroupReportService.groupSummary(context.getTenantId(), customerId,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 导出核心报表，导出明细必须来自服务端重新查询结果。
     */
    @PostMapping("/reports/{reportType}/export")
    public ApiResponse<Map<String, Object>> exportTenantReport(Authentication authentication,
                                                               @PathVariable String reportType,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        String reportName = "team".equals(reportType) ? "团队报表" : "经营报表";
        Map<String, Object> filters = reportExportFilters(body);
        Map<String, Object> report = reportCenterService.queryReport(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), reportType, filters);
        return ApiResponse.success(reportExportService.exportDetailReport(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), reportName, reportExportScope(body), String.valueOf(context.getUserId()),
                stringList(body == null ? null : body.get("metricDefinitions")), reportExportFields(body),
                reportDetailRows(report)));
    }

    /**
     * 查询报表导出任务，普通成员只读取自己的任务。
     */
    @GetMapping("/reports/exports")
    public ApiResponse<List<Map<String, Object>>> reportExportTasks(Authentication authentication) {
        TenantContext context = context(authentication);
        return ApiResponse.success(reportExportAuditService.exportTasks(context.getTenantId(), context.getUserId(),
                context.getRoleCode()));
    }

    /**
     * 下载报表导出任务，任务归属和有效期由审计服务校验。
     */
    @GetMapping("/reports/exports/{taskId}/download")
    public ApiResponse<Map<String, Object>> downloadReportExportTask(Authentication authentication,
                                                                    @PathVariable String taskId) {
        TenantContext context = context(authentication);
        return ApiResponse.success(reportExportAuditService.downloadTask(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), taskId));
    }

    /**
     * 解析并校验当前租户登录上下文。
     */
    private TenantContext context(Authentication authentication) {
        return tenantRequestGuard.requireActiveTenant(authentication);
    }

    /**
     * 提取导出时间范围说明。
     */
    @SuppressWarnings("unchecked")
    private String reportExportScope(Map<String, Object> body) {
        Object filters = body == null ? null : body.get("filters");
        if (filters instanceof Map) {
            Object startDate = ((Map<String, Object>) filters).get("startDate");
            Object endDate = ((Map<String, Object>) filters).get("endDate");
            if (startDate != null || endDate != null) {
                return String.valueOf(startDate == null ? "-" : startDate)
                        + " 至 " + String.valueOf(endDate == null ? "-" : endDate);
            }
        }
        return "当前可见范围";
    }

    /**
     * 提取报表筛选条件，非对象结构按空筛选处理。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> reportExportFilters(Map<String, Object> body) {
        Object filters = body == null ? null : body.get("filters");
        return filters instanceof Map ? (Map<String, Object>) filters : Collections.emptyMap();
    }

    /**
     * 提取导出字段偏好，最终白名单仍由导出服务裁决。
     */
    private List<String> reportExportFields(Map<String, Object> body) {
        Object fields = body == null ? null : body.get("fields");
        if (!(fields instanceof List)) {
            return null;
        }
        List<String> result = new ArrayList<>();
        for (Object item : (List<?>) fields) {
            if (item != null && !String.valueOf(item).trim().isEmpty()) {
                result.add(String.valueOf(item).trim());
            }
        }
        return result;
    }

    /**
     * 只读取服务端报表结果中的明细行。
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> reportDetailRows(Map<String, Object> report) {
        Object rows = report == null ? null : report.get("detailRows");
        return rows instanceof List ? (List<Map<String, Object>>) rows : Collections.emptyList();
    }

    /**
     * 读取指标口径列表，空值时使用稳定脱敏说明。
     */
    private List<String> stringList(Object value) {
        if (!(value instanceof List)) {
            return Collections.singletonList("导出字段按当前权限和敏感信息脱敏口径生成");
        }
        List<String> result = new ArrayList<>();
        for (Object item : (List<?>) value) {
            if (item != null && !String.valueOf(item).trim().isEmpty()) {
                result.add(String.valueOf(item).trim());
            }
        }
        return result.isEmpty()
                ? Collections.singletonList("导出字段按当前权限和敏感信息脱敏口径生成") : result;
    }

    /**
     * 组装轻量删除响应。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int index = 0; index < values.length; index += 2) {
            result.put(String.valueOf(values[index]), values[index + 1]);
        }
        return result;
    }
}
