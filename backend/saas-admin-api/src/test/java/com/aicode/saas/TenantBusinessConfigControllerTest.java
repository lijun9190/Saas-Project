package com.aicode.saas;

import com.aicode.saas.api.TenantBusinessConfigController;
import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.LoginUser;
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
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户业务配置中心控制器测试，验证配置接口只使用登录态租户和服务端权限。
 */
class TenantBusinessConfigControllerTest {

    /**
     * 验证编号规则查询和保存都走配置中心权限，并把租户和操作者从登录态透传给服务。
     */
    @Test
    void shouldExposeTenantNumberingRuleConfigApis() {
        TenantNumberingRuleService numberingRuleService = mock(TenantNumberingRuleService.class);
        TenantBusinessRuleConfigService businessRuleConfigService = mock(TenantBusinessRuleConfigService.class);
        when(numberingRuleService.rules(88L)).thenReturn(Collections.singletonList(row("objectType", "customer")));
        when(numberingRuleService.saveRule(88L, 10L, row("objectType", "customer")))
                .thenReturn(row("objectType", "customer", "prefix", "CUST"));
        when(businessRuleConfigService.rules(88L)).thenReturn(Collections.singletonList(row("ruleKey", "renewal_reminder_days")));
        when(businessRuleConfigService.saveRule(88L, 10L, row("ruleKey", "renewal_reminder_days", "ruleValue", "45")))
                .thenReturn(row("ruleKey", "renewal_reminder_days", "ruleValue", "45"));
        RbacPermissionService permissionService = mock(RbacPermissionService.class);
        TenantBusinessConfigController controller = new TenantBusinessConfigController(permissionService,
                profileService(), mock(TenantBusinessConfigService.class), mock(TenantDictionaryConfigService.class),
                mock(TenantStageConfigService.class), mock(TenantFieldConfigService.class), numberingRuleService,
                businessRuleConfigService, mock(TenantInitializationTemplateService.class),
                mock(TenantConfigHistoryService.class), mock(TenantBusinessConfigMetadataService.class));

        ApiResponse<List<Map<String, Object>>> listResponse = controller.numberingRules(auth());
        ApiResponse<Map<String, Object>> saveResponse = controller.saveNumberingRule(auth(), row("objectType", "customer"));
        ApiResponse<List<Map<String, Object>>> businessRuleList = controller.businessRules(auth());
        ApiResponse<Map<String, Object>> businessRuleSave = controller.saveBusinessRule(auth(),
                row("ruleKey", "renewal_reminder_days", "ruleValue", "45"));

        assertEquals("customer", listResponse.getData().get(0).get("objectType"));
        assertEquals("CUST", saveResponse.getData().get("prefix"));
        assertEquals("renewal_reminder_days", businessRuleList.getData().get(0).get("ruleKey"));
        assertEquals("45", businessRuleSave.getData().get("ruleValue"));
        verify(permissionService, times(2)).requirePermission("tenant", "tenant_admin", "crm.config.view");
        verify(permissionService, times(2)).requirePermission("tenant", "tenant_admin", "crm.config.manage");
        verify(numberingRuleService).rules(88L);
        verify(numberingRuleService).saveRule(88L, 10L, row("objectType", "customer"));
        verify(businessRuleConfigService).rules(88L);
        verify(businessRuleConfigService).saveRule(88L, 10L,
                row("ruleKey", "renewal_reminder_days", "ruleValue", "45"));
    }

    /**
     * 验证初始化和配置历史入口都使用当前登录态租户，并由服务端权限控制。
     */
    @Test
    void shouldExposeInitializationAndConfigHistoryApis() {
        TenantInitializationTemplateService initializationTemplateService = mock(TenantInitializationTemplateService.class);
        TenantConfigHistoryService configHistoryService = mock(TenantConfigHistoryService.class);
        when(initializationTemplateService.initializationStatus(88L))
                .thenReturn(row("status", "pending"));
        when(initializationTemplateService.applyDefaultTemplate(88L, 10L, "首次进入配置中心补偿初始化"))
                .thenReturn(row("status", "success"));
        when(initializationTemplateService.defaultTemplate("tenant", "tenant_admin"))
                .thenReturn(row("maintainable", false));
        when(configHistoryService.histories(88L, "business_rule", "renewal_reminder_days"))
                .thenReturn(Collections.singletonList(row("beforeValue", "30", "afterValue", "45")));
        when(configHistoryService.impactPreview("business_rule", "renewal_reminder_days"))
                .thenReturn(row("impactScope", "影响续约风险"));
        when(configHistoryService.restoreBusinessConfigDefault(88L, 10L, "business_rule",
                "renewal_reminder_days", "恢复默认值"))
                .thenReturn(row("configValue", "30"));
        RbacPermissionService permissionService = mock(RbacPermissionService.class);
        TenantBusinessConfigController controller = new TenantBusinessConfigController(permissionService,
                profileService(), mock(TenantBusinessConfigService.class), mock(TenantDictionaryConfigService.class),
                mock(TenantStageConfigService.class), mock(TenantFieldConfigService.class),
                mock(TenantNumberingRuleService.class), mock(TenantBusinessRuleConfigService.class),
                initializationTemplateService, configHistoryService, mock(TenantBusinessConfigMetadataService.class));

        ApiResponse<Map<String, Object>> status = controller.initializationStatus(auth());
        ApiResponse<Map<String, Object>> apply = controller.applyInitialization(auth(),
                row("reason", "首次进入配置中心补偿初始化"));
        ApiResponse<Map<String, Object>> template = controller.initializationTemplate(auth());
        ApiResponse<List<Map<String, Object>>> history = controller.configHistory(auth(),
                "business_rule", "renewal_reminder_days");
        ApiResponse<Map<String, Object>> impact = controller.configImpact(auth(),
                "business_rule", "renewal_reminder_days");
        ApiResponse<Map<String, Object>> restored = controller.restoreBusinessConfigDefault(auth(),
                row("configCategory", "business_rule", "configKey", "renewal_reminder_days", "reason", "恢复默认值"));

        assertEquals("pending", status.getData().get("status"));
        assertEquals("success", apply.getData().get("status"));
        assertEquals(false, template.getData().get("maintainable"));
        assertEquals("45", history.getData().get(0).get("afterValue"));
        assertEquals("影响续约风险", impact.getData().get("impactScope"));
        assertEquals("30", restored.getData().get("configValue"));
        verify(permissionService, times(4)).requirePermission("tenant", "tenant_admin", "crm.config.view");
        verify(permissionService).requirePermission("tenant", "tenant_admin", "crm.config.manage");
        verify(permissionService).requirePermission("tenant", "tenant_admin", "crm.config.restore");
    }

    /**
     * 验证配置中心元数据入口只读展示业务化表单定义和安全边界。
     */
    @Test
    void shouldExposeBusinessConfigMetadataWithViewPermission() {
        TenantBusinessConfigMetadataService metadataService = mock(TenantBusinessConfigMetadataService.class);
        when(metadataService.metadata("tenant", "tenant_admin")).thenReturn(row("groups", Collections.emptyList()));
        RbacPermissionService permissionService = mock(RbacPermissionService.class);
        TenantBusinessConfigController controller = new TenantBusinessConfigController(permissionService,
                profileService(), mock(TenantBusinessConfigService.class), mock(TenantDictionaryConfigService.class),
                mock(TenantStageConfigService.class), mock(TenantFieldConfigService.class),
                mock(TenantNumberingRuleService.class), mock(TenantBusinessRuleConfigService.class),
                mock(TenantInitializationTemplateService.class), mock(TenantConfigHistoryService.class),
                metadataService);

        ApiResponse<Map<String, Object>> response = controller.businessConfigMetadata(auth());

        assertEquals(Collections.emptyList(), response.getData().get("groups"));
        verify(permissionService).requirePermission("tenant", "tenant_admin", "crm.config.view");
        verify(metadataService).metadata("tenant", "tenant_admin");
    }

    private TenantProfileService profileService() {
        return mock(TenantProfileService.class);
    }

    private Authentication auth() {
        Authentication authentication = mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn(new LoginUser(10L, 88L, "admin@example.com", "tenant", "tenant_admin"));
        return authentication;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
