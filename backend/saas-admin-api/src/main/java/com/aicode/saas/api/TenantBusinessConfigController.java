package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.TenantContext;
import com.aicode.saas.security.TenantRequestGuard;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantBusinessConfigService;
import com.aicode.saas.service.TenantBusinessConfigMetadataService;
import com.aicode.saas.service.TenantBusinessRuleConfigService;
import com.aicode.saas.service.TenantConfigHistoryService;
import com.aicode.saas.service.TenantDictionaryConfigService;
import com.aicode.saas.service.TenantFieldConfigService;
import com.aicode.saas.service.TenantInitializationTemplateService;
import com.aicode.saas.service.TenantNumberingRuleService;
import com.aicode.saas.service.TenantProfileService;
import com.aicode.saas.service.TenantStageConfigService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 租户业务配置中心控制器，承接基础配置、字典、阶段和字段显示配置入口。
 */
@RestController
@RequestMapping("/api/tenant/crm")
public class TenantBusinessConfigController {
    private final TenantRequestGuard tenantRequestGuard;
    private final TenantBusinessConfigService businessConfigService;
    private final TenantDictionaryConfigService dictionaryConfigService;
    private final TenantStageConfigService stageConfigService;
    private final TenantFieldConfigService fieldConfigService;
    private final TenantNumberingRuleService numberingRuleService;
    private final TenantBusinessRuleConfigService businessRuleConfigService;
    private final TenantInitializationTemplateService initializationTemplateService;
    private final TenantConfigHistoryService configHistoryService;
    private final TenantBusinessConfigMetadataService metadataService;

    /**
     * 注入配置中心依赖，控制器只负责登录态、权限断言和响应包装。
     */
    @Autowired
    public TenantBusinessConfigController(TenantRequestGuard tenantRequestGuard,
                                          TenantBusinessConfigService businessConfigService,
                                          TenantDictionaryConfigService dictionaryConfigService,
                                          TenantStageConfigService stageConfigService,
                                          TenantFieldConfigService fieldConfigService,
                                          TenantNumberingRuleService numberingRuleService,
                                          TenantBusinessRuleConfigService businessRuleConfigService,
                                          TenantInitializationTemplateService initializationTemplateService,
                                          TenantConfigHistoryService configHistoryService,
                                          TenantBusinessConfigMetadataService metadataService) {
        this.tenantRequestGuard = tenantRequestGuard;
        this.businessConfigService = businessConfigService;
        this.dictionaryConfigService = dictionaryConfigService;
        this.stageConfigService = stageConfigService;
        this.fieldConfigService = fieldConfigService;
        this.numberingRuleService = numberingRuleService;
        this.businessRuleConfigService = businessRuleConfigService;
        this.initializationTemplateService = initializationTemplateService;
        this.configHistoryService = configHistoryService;
        this.metadataService = metadataService;
    }

    /**
     * 保留旧控制器单测构造方式，生产装配仍只使用统一守卫构造器。
     */
    public TenantBusinessConfigController(RbacPermissionService rbacPermissionService,
                                          TenantProfileService tenantProfileService,
                                          TenantBusinessConfigService businessConfigService,
                                          TenantDictionaryConfigService dictionaryConfigService,
                                          TenantStageConfigService stageConfigService,
                                          TenantFieldConfigService fieldConfigService,
                                          TenantNumberingRuleService numberingRuleService,
                                          TenantBusinessRuleConfigService businessRuleConfigService,
                                          TenantInitializationTemplateService initializationTemplateService,
                                          TenantConfigHistoryService configHistoryService,
                                          TenantBusinessConfigMetadataService metadataService) {
        this(new TenantRequestGuard(tenantProfileService, rbacPermissionService), businessConfigService,
                dictionaryConfigService, stageConfigService, fieldConfigService, numberingRuleService,
                businessRuleConfigService, initializationTemplateService, configHistoryService, metadataService);
    }

    /**
     * 查询业务化配置中心元数据，前端据此渲染业务名称、控件类型、影响范围和安全边界。
     */
    @GetMapping("/business-config-metadata")
    public ApiResponse<Map<String, Object>> businessConfigMetadata(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.view");
        return ApiResponse.success(metadataService.metadata("tenant", context.getRoleCode()));
    }

    /**
     * 查询平台默认初始化模板，租户侧只查看继承结果，不具备维护权限。
     */
    @GetMapping("/initialization-template")
    public ApiResponse<Map<String, Object>> initializationTemplate(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.view");
        return ApiResponse.success(initializationTemplateService.defaultTemplate("tenant", context.getRoleCode()));
    }

    /**
     * 查询当前租户初始化状态，用于租户设置页展示是否已应用默认模板。
     */
    @GetMapping("/initialization/status")
    public ApiResponse<Map<String, Object>> initializationStatus(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.view");
        return ApiResponse.success(initializationTemplateService.initializationStatus(context.getTenantId()));
    }

    /**
     * 手动应用默认初始化模板，服务层保证幂等且不覆盖租户已修改配置。
     */
    @PostMapping("/initialization/apply")
    public ApiResponse<Map<String, Object>> applyInitialization(Authentication authentication,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.manage");
        return ApiResponse.success(initializationTemplateService.applyDefaultTemplate(context.getTenantId(),
                context.getUserId(), stringValue(body == null ? null : body.get("reason"))));
    }

    /**
     * 查询配置历史，历史记录按租户、分类和配置键强制过滤。
     */
    @GetMapping("/config-history")
    public ApiResponse<List<Map<String, Object>>> configHistory(Authentication authentication,
                                                                @RequestParam String configCategory,
                                                                @RequestParam String configKey) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.view");
        return ApiResponse.success(configHistoryService.histories(context.getTenantId(), configCategory, configKey));
    }

    /**
     * 查询恢复默认值影响范围，前端确认弹窗展示该结果。
     */
    @GetMapping("/config-impact")
    public ApiResponse<Map<String, Object>> configImpact(Authentication authentication,
                                                         @RequestParam String configCategory,
                                                         @RequestParam String configKey) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.view");
        return ApiResponse.success(configHistoryService.impactPreview(configCategory, configKey));
    }

    /**
     * 查询当前租户配置中心基础配置，平台默认配置只读展示。
     */
    @GetMapping("/business-configs")
    public ApiResponse<List<Map<String, Object>>> businessConfigs(Authentication authentication,
                                                                  @RequestParam String category) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.view");
        return ApiResponse.success(businessConfigService.configs(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), category));
    }

    /**
     * 保存当前租户覆盖配置，租户编号来自登录态而不是请求体。
     */
    @PostMapping("/business-configs")
    public ApiResponse<Map<String, Object>> saveBusinessConfig(Authentication authentication,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.manage");
        return ApiResponse.success(businessConfigService.saveConfig(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), body));
    }

    /**
     * 恢复配置默认值，只清理当前租户覆盖配置并写入审计。
     */
    @PostMapping("/business-configs/restore-default")
    public ApiResponse<Map<String, Object>> restoreBusinessConfigDefault(Authentication authentication,
                                                                         @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.restore");
        return ApiResponse.success(configHistoryService.restoreBusinessConfigDefault(context.getTenantId(),
                context.getUserId(), stringValue(body.get("configCategory")), stringValue(body.get("configKey")),
                stringValue(body.get("reason"))));
    }

    /**
     * 查询当前租户受控业务规则，返回默认值、边界和业务说明。
     */
    @GetMapping("/business-rules")
    public ApiResponse<List<Map<String, Object>>> businessRules(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.view");
        return ApiResponse.success(businessRuleConfigService.rules(context.getTenantId()));
    }

    /**
     * 保存当前租户受控业务规则，规则值只影响后续计算和新建记录。
     */
    @PostMapping("/business-rules")
    public ApiResponse<Map<String, Object>> saveBusinessRule(Authentication authentication,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.manage");
        return ApiResponse.success(businessRuleConfigService.saveRule(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 查询当前租户业务字典项，缺失配置时回退平台默认字典。
     */
    @GetMapping("/dictionary-configs")
    public ApiResponse<List<Map<String, Object>>> dictionaryConfigs(Authentication authentication,
                                                                    @RequestParam String dictionaryType) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.view");
        return ApiResponse.success(dictionaryConfigService.dictionaryItems(context.getTenantId(), dictionaryType));
    }

    /**
     * 保存当前租户字典项，服务层不提供物理删除入口。
     */
    @PostMapping("/dictionary-configs")
    public ApiResponse<Map<String, Object>> saveDictionaryConfig(Authentication authentication,
                                                                 @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.manage");
        return ApiResponse.success(dictionaryConfigService.saveDictionaryItem(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 启用或停用当前租户字典项，已引用项通过停用保留历史含义。
     */
    @PatchMapping("/dictionary-configs/{itemCode}/status")
    public ApiResponse<Map<String, Object>> changeDictionaryStatus(Authentication authentication,
                                                                   @PathVariable String itemCode,
                                                                   @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.manage");
        return ApiResponse.success(dictionaryConfigService.changeItemStatus(context.getTenantId(), context.getUserId(),
                stringValue(body.get("dictionaryType")), itemCode, booleanValue(body.get("enabled"), true)));
    }

    /**
     * 查询当前租户阶段配置，支持销售、客户生命周期、工单和合同状态口径。
     */
    @GetMapping("/stage-configs")
    public ApiResponse<List<Map<String, Object>>> stageConfigs(Authentication authentication,
                                                               @RequestParam String stageGroup) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.view");
        return ApiResponse.success(stageConfigService.stages(context.getTenantId(), stageGroup));
    }

    /**
     * 保存当前租户阶段配置，阶段类型和分组由服务层白名单校验。
     */
    @PostMapping("/stage-configs")
    public ApiResponse<Map<String, Object>> saveStageConfig(Authentication authentication,
                                                            @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.manage");
        return ApiResponse.success(stageConfigService.saveStage(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 启用或停用阶段，默认阶段仍被依赖时服务层会拒绝。
     */
    @PatchMapping("/stage-configs/{stageCode}/status")
    public ApiResponse<Map<String, Object>> changeStageStatus(Authentication authentication,
                                                              @PathVariable String stageCode,
                                                              @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.manage");
        return ApiResponse.success(stageConfigService.changeStageStatus(context.getTenantId(), context.getUserId(),
                stringValue(body.get("stageGroup")), stageCode, booleanValue(body.get("enabled"), true),
                intValue(body.get("activeDependencyCount"), 0)));
    }

    /**
     * 查询当前租户列表字段显示配置，字段编码全部来自服务端白名单。
     */
    @GetMapping("/field-configs")
    public ApiResponse<List<Map<String, Object>>> fieldConfigs(Authentication authentication,
                                                               @RequestParam String objectType) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.view");
        return ApiResponse.success(fieldConfigService.listFields(context.getTenantId(), context.getUserId(), objectType));
    }

    /**
     * 保存列表字段显示配置，字段只影响当前租户或当前用户视图。
     */
    @PostMapping("/field-configs/list-fields")
    public ApiResponse<Map<String, Object>> saveFieldConfigs(Authentication authentication,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.manage");
        return ApiResponse.success(fieldConfigService.saveListFields(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 查询当前租户自动编号规则，未覆盖对象展示平台默认规则。
     */
    @GetMapping("/numbering-rules")
    public ApiResponse<List<Map<String, Object>>> numberingRules(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.view");
        return ApiResponse.success(numberingRuleService.rules(context.getTenantId()));
    }

    /**
     * 保存当前租户自动编号规则，规则对象和日期格式由服务层白名单校验。
     */
    @PostMapping("/numbering-rules")
    public ApiResponse<Map<String, Object>> saveNumberingRule(Authentication authentication,
                                                              @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.manage");
        return ApiResponse.success(numberingRuleService.saveRule(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 解析租户上下文并校验企业仍可用，避免停用租户访问配置中心。
     */
    private TenantContext tenantContext(Authentication authentication) {
        return tenantRequestGuard.requireActiveTenant(authentication);
    }

    /**
     * 执行服务端 RBAC 断言，前端菜单隐藏不能作为配置安全边界。
     */
    private void requireTenantPermission(TenantContext context, String permissionCode) {
        tenantRequestGuard.requirePermission(context, permissionCode);
    }

    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value).trim();
    }

    private boolean booleanValue(Object value, boolean defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        return value instanceof Boolean ? (Boolean) value : Boolean.parseBoolean(String.valueOf(value));
    }

    private int intValue(Object value, int defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        return value instanceof Number ? ((Number) value).intValue() : Integer.parseInt(String.valueOf(value).trim());
    }
}
