package com.aicode.saas;

import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.auth.model.LoginLog;
import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ReportViewMapper;
import com.aicode.saas.module.crm.mapper.TenantBusinessConfigMapper;
import com.aicode.saas.module.crm.mapper.TenantDictionaryItemMapper;
import com.aicode.saas.module.crm.mapper.TenantInitializationStatusMapper;
import com.aicode.saas.module.crm.mapper.TenantNumberingRuleMapper;
import com.aicode.saas.module.crm.mapper.TenantStageConfigMapper;
import com.aicode.saas.module.crm.model.TenantInitializationStatus;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.PlatformTenantDeliveryStatusHistoryMapper;
import com.aicode.saas.module.tenant.mapper.PlatformTenantDeliveryStatusMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.PlatformTenantDeliveryStatus;
import com.aicode.saas.module.tenant.model.PlatformTenantDeliveryStatusHistory;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.PlatformTenantDeliveryService;
import com.aicode.saas.service.RbacPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台租户交付状态服务测试，验证交付阶段与租户启停状态、计费动作保持隔离。
 */
class PlatformTenantDeliveryServiceTest {

    /**
     * 验证首次设置交付状态会创建当前状态、写入历史和平台审计，但不修改租户启停状态。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateDeliveryStatusHistoryAndAuditWithoutChangingTenantAccountStatus() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformTenantDeliveryStatusMapper statusMapper = mock(PlatformTenantDeliveryStatusMapper.class);
        PlatformTenantDeliveryStatusHistoryMapper historyMapper = mock(PlatformTenantDeliveryStatusHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(statusMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        PlatformTenantDeliveryService service = deliveryService(tenantMapper, statusMapper, historyMapper,
                auditLogMapper, rbacPermissionService);

        Map<String, Object> result = service.changeDeliveryStatus(2L, "platform", "platform_operator", 88L,
                map("deliveryStatus", "pending_training", "reason", "初始化已完成，安排管理员培训"));

        assertEquals(88L, result.get("tenantId"));
        assertEquals("pending_training", result.get("deliveryStatus"));
        assertEquals(null, result.get("previousStatus"));
        assertEquals("初始化已完成，安排管理员培训", result.get("reason"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
        verify(tenantMapper, never()).updateById(any(Tenant.class));

        ArgumentCaptor<PlatformTenantDeliveryStatus> statusCaptor =
                ArgumentCaptor.forClass(PlatformTenantDeliveryStatus.class);
        verify(statusMapper).insert(statusCaptor.capture());
        PlatformTenantDeliveryStatus status = statusCaptor.getValue();
        assertEquals(88L, status.getTenantId());
        assertEquals("pending_training", status.getDeliveryStatus());
        assertEquals(null, status.getPreviousStatus());
        assertEquals(2L, status.getChangedByUserId());
        assertNotNull(status.getChangedAt());

        ArgumentCaptor<PlatformTenantDeliveryStatusHistory> historyCaptor =
                ArgumentCaptor.forClass(PlatformTenantDeliveryStatusHistory.class);
        verify(historyMapper).insert(historyCaptor.capture());
        PlatformTenantDeliveryStatusHistory history = historyCaptor.getValue();
        assertEquals(88L, history.getTenantId());
        assertEquals(null, history.getFromStatus());
        assertEquals("pending_training", history.getToStatus());
        assertEquals("初始化已完成，安排管理员培训", history.getReason());
        assertEquals(2L, history.getChangedByUserId());
        assertNotNull(history.getChangedAt());

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        AuditLog audit = auditCaptor.getValue();
        assertEquals(null, audit.getTenantId());
        assertEquals(2L, audit.getActorUserId());
        assertEquals("tenant.delivery_status_changed", audit.getAction());
        assertEquals("平台租户 88 交付状态由 未设置 更新为 pending_training，原因=初始化已完成，安排管理员培训；仅更新内部交付状态，不触发计费、合同或外部通知",
                audit.getDetail());
    }

    /**
     * 验证已有交付状态再次流转时会保留上一状态，并把本次状态写入独立历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateExistingDeliveryStatusWithPreviousStatus() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformTenantDeliveryStatusMapper statusMapper = mock(PlatformTenantDeliveryStatusMapper.class);
        PlatformTenantDeliveryStatusHistoryMapper historyMapper = mock(PlatformTenantDeliveryStatusHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformTenantDeliveryStatus existing = new PlatformTenantDeliveryStatus(11L, 88L,
                "pending_training", null, "等待培训", 1L);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(statusMapper.selectOne(any(QueryWrapper.class))).thenReturn(existing);
        PlatformTenantDeliveryService service = deliveryService(tenantMapper, statusMapper, historyMapper,
                auditLogMapper, rbacPermissionService);

        Map<String, Object> result = service.changeDeliveryStatus(2L, "platform", "platform_admin", 88L,
                map("deliveryStatus", "trial", "reason", "培训完成，进入试用跟进"));

        assertEquals("trial", result.get("deliveryStatus"));
        assertEquals("pending_training", result.get("previousStatus"));
        assertEquals("pending_training", existing.getPreviousStatus());
        assertEquals("trial", existing.getDeliveryStatus());
        assertEquals("培训完成，进入试用跟进", existing.getReason());
        verify(statusMapper).updateById(existing);
        ArgumentCaptor<PlatformTenantDeliveryStatusHistory> historyCaptor =
                ArgumentCaptor.forClass(PlatformTenantDeliveryStatusHistory.class);
        verify(historyMapper).insert(historyCaptor.capture());
        assertEquals("pending_training", historyCaptor.getValue().getFromStatus());
        assertEquals("trial", historyCaptor.getValue().getToStatus());
    }

    /**
     * 验证交付状态历史按平台只读视图返回，便于后续工作台展示操作过程。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListDeliveryStatusHistoryRows() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformTenantDeliveryStatusMapper statusMapper = mock(PlatformTenantDeliveryStatusMapper.class);
        PlatformTenantDeliveryStatusHistoryMapper historyMapper = mock(PlatformTenantDeliveryStatusHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(historyMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new PlatformTenantDeliveryStatusHistory(1L, 88L, "initialized",
                        "pending_training", "待培训", 2L),
                new PlatformTenantDeliveryStatusHistory(2L, 88L, "pending_training",
                        "trial", "进入试用", 3L)
        ));
        PlatformTenantDeliveryService service = deliveryService(tenantMapper, statusMapper, historyMapper,
                auditLogMapper, rbacPermissionService);

        List<Map<String, Object>> rows = service.deliveryStatusHistory("platform", "platform_operator", 88L);

        assertEquals(2, rows.size());
        assertEquals(88L, rows.get(0).get("tenantId"));
        assertEquals("initialized", rows.get(0).get("fromStatus"));
        assertEquals("pending_training", rows.get(0).get("toStatus"));
        assertEquals("待培训", rows.get(0).get("reason"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
    }

    /**
     * 验证租户侧角色不能调用平台交付状态能力，避免普通租户访问平台运营数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectTenantScopeBeforeTouchingDeliveryData() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformTenantDeliveryStatusMapper statusMapper = mock(PlatformTenantDeliveryStatusMapper.class);
        PlatformTenantDeliveryStatusHistoryMapper historyMapper = mock(PlatformTenantDeliveryStatusHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformTenantDeliveryService service = deliveryService(tenantMapper, statusMapper, historyMapper,
                auditLogMapper, rbacPermissionService);

        assertThrows(AccessDeniedException.class, () -> service.changeDeliveryStatus(2L, "tenant", "owner", 88L,
                map("deliveryStatus", "trial", "reason", "租户侧误调用")));

        verify(tenantMapper, never()).selectById(any());
        verify(statusMapper, never()).selectOne(any(QueryWrapper.class));
        verify(rbacPermissionService, never()).requirePermission(any(), any(), any());
    }

    /**
     * 验证交付状态和原因必须符合运营枚举，防止任意文本污染平台交付流程。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectUnsupportedDeliveryStatusAndBlankReason() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformTenantDeliveryStatusMapper statusMapper = mock(PlatformTenantDeliveryStatusMapper.class);
        PlatformTenantDeliveryStatusHistoryMapper historyMapper = mock(PlatformTenantDeliveryStatusHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        PlatformTenantDeliveryService service = deliveryService(tenantMapper, statusMapper, historyMapper,
                auditLogMapper, rbacPermissionService);

        assertThrows(IllegalArgumentException.class, () -> service.changeDeliveryStatus(2L, "platform",
                "platform_admin", 88L, map("deliveryStatus", "paid", "reason", "不能接真实支付状态")));
        assertThrows(IllegalArgumentException.class, () -> service.changeDeliveryStatus(2L, "platform",
                "platform_admin", 88L, map("deliveryStatus", "trial", "reason", "  ")));
    }

    /**
     * 验证交付聚合只返回初始化、配置类别、管理员和模块启用摘要，不泄露租户具体配置值。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAggregateInitializationConfigurationAndAdminReadinessWithoutSensitiveConfigValues() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformTenantDeliveryStatusMapper statusMapper = mock(PlatformTenantDeliveryStatusMapper.class);
        PlatformTenantDeliveryStatusHistoryMapper historyMapper = mock(PlatformTenantDeliveryStatusHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantInitializationStatusMapper initializationStatusMapper = mock(TenantInitializationStatusMapper.class);
        TenantDictionaryItemMapper dictionaryMapper = mock(TenantDictionaryItemMapper.class);
        TenantStageConfigMapper stageMapper = mock(TenantStageConfigMapper.class);
        TenantNumberingRuleMapper numberingRuleMapper = mock(TenantNumberingRuleMapper.class);
        TenantBusinessConfigMapper businessConfigMapper = mock(TenantBusinessConfigMapper.class);
        ReportViewMapper reportViewMapper = mock(ReportViewMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(initializationStatusMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantInitializationStatus(1L, 88L, "v1", "failed",
                        0, 0, "字典初始化组件不可用", "平台创建后自动初始化"));
        when(dictionaryMapper.selectCount(any(QueryWrapper.class))).thenReturn(10L);
        when(stageMapper.selectCount(any(QueryWrapper.class))).thenReturn(11L);
        when(numberingRuleMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L);
        when(businessConfigMapper.selectCount(any(QueryWrapper.class))).thenReturn(5L);
        when(reportViewMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(21L, 88L, 301L, "owner")
        ));
        when(userAccountMapper.selectById(301L)).thenReturn(new UserAccount(301L, "管理员", "admin@example.com", "hash"));
        when(loginLogMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        PlatformTenantDeliveryService service = deliveryService(tenantMapper, statusMapper, historyMapper,
                auditLogMapper, rbacPermissionService, initializationStatusMapper, dictionaryMapper, stageMapper,
                numberingRuleMapper, businessConfigMapper, reportViewMapper, tenantMemberMapper, userAccountMapper,
                loginLogMapper);

        Map<String, Object> summary = service.deliveryReadinessSummary("platform", "platform_operator", 88L);

        assertEquals("failed", summary.get("initializationStatus"));
        assertEquals("字典初始化组件不可用", summary.get("initializationLastError"));
        assertEquals(3, summary.get("completedConfigCategoryCount"));
        assertEquals(5, summary.get("totalConfigCategoryCount"));
        assertEquals(60, summary.get("configurationCompletionPercent"));
        assertEquals("incomplete", summary.get("configurationStatus"));
        assertEquals("active_not_logged_in", summary.get("administratorStatus"));
        assertEquals(1, summary.get("activeAdminCount"));
        assertEquals(false, summary.get("adminEverLoggedIn"));
        assertTrue(((List<String>) summary.get("suggestions")).contains("重新执行租户初始化模板并查看失败组件"));
        assertTrue(((List<String>) summary.get("suggestions")).contains("补齐自动编号规则、默认报表视图等缺失配置类别"));
        assertTrue(((List<String>) summary.get("suggestions")).contains("联系租户管理员完成首次登录"));
        List<Map<String, Object>> categories = (List<Map<String, Object>>) summary.get("configurationCategories");
        assertEquals("dictionary", categories.get(0).get("category"));
        assertEquals(10L, categories.get(0).get("presentCount"));
        assertEquals(true, categories.get(0).get("complete"));
        assertEquals("report_view", categories.get(4).get("category"));
        assertEquals(false, categories.get(4).get("complete"));
        Map<String, Object> modules = (Map<String, Object>) summary.get("keyModules");
        assertEquals(true, modules.get("dictionaryConfigured"));
        assertEquals(false, modules.get("reportViewConfigured"));
        String responseText = String.valueOf(summary);
        assertFalse(responseText.contains("configValue"));
        assertFalse(responseText.contains("defaultValue"));
        assertFalse(responseText.contains("admin@example.com"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
    }

    /**
     * 验证租户侧角色不能读取平台交付聚合结果。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectTenantScopeWhenReadingDeliveryReadinessSummary() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformTenantDeliveryStatusMapper statusMapper = mock(PlatformTenantDeliveryStatusMapper.class);
        PlatformTenantDeliveryStatusHistoryMapper historyMapper = mock(PlatformTenantDeliveryStatusHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformTenantDeliveryService service = deliveryService(tenantMapper, statusMapper, historyMapper,
                auditLogMapper, rbacPermissionService);

        assertThrows(AccessDeniedException.class,
                () -> service.deliveryReadinessSummary("tenant", "owner", 88L));

        verify(tenantMapper, never()).selectById(any());
        verify(rbacPermissionService, never()).requirePermission(any(), any(), any());
    }

    /**
     * 验证交付工作台列表按租户生成聚合行，并基于初始化、配置和管理员状态计算风险等级。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildDeliveryWorkbenchRowsWithRiskAndRecentOperation() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformTenantDeliveryStatusMapper statusMapper = mock(PlatformTenantDeliveryStatusMapper.class);
        PlatformTenantDeliveryStatusHistoryMapper historyMapper = mock(PlatformTenantDeliveryStatusHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantInitializationStatusMapper initializationStatusMapper = mock(TenantInitializationStatusMapper.class);
        TenantDictionaryItemMapper dictionaryMapper = mock(TenantDictionaryItemMapper.class);
        TenantStageConfigMapper stageMapper = mock(TenantStageConfigMapper.class);
        TenantNumberingRuleMapper numberingRuleMapper = mock(TenantNumberingRuleMapper.class);
        TenantBusinessConfigMapper businessConfigMapper = mock(TenantBusinessConfigMapper.class);
        ReportViewMapper reportViewMapper = mock(ReportViewMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Tenant(88L, "真实企业")));
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(statusMapper.selectOne(any(QueryWrapper.class))).thenReturn(new PlatformTenantDeliveryStatus(9L, 88L,
                "pending_training", "initialized", "等待管理员培训", 2L));
        when(initializationStatusMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantInitializationStatus(1L, 88L, "v1", "failed",
                        0, 0, "初始化失败", "平台自动初始化"));
        when(dictionaryMapper.selectCount(any(QueryWrapper.class))).thenReturn(10L);
        when(stageMapper.selectCount(any(QueryWrapper.class))).thenReturn(11L);
        when(numberingRuleMapper.selectCount(any(QueryWrapper.class))).thenReturn(4L);
        when(businessConfigMapper.selectCount(any(QueryWrapper.class))).thenReturn(5L);
        when(reportViewMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(21L, 88L, 301L, "owner")
        ));
        when(userAccountMapper.selectById(301L)).thenReturn(new UserAccount(301L, "管理员", "admin@example.com", "hash"));
        when(loginLogMapper.selectCount(any(QueryWrapper.class))).thenReturn(1L);
        PlatformTenantDeliveryService service = deliveryService(tenantMapper, statusMapper, historyMapper,
                auditLogMapper, rbacPermissionService, initializationStatusMapper, dictionaryMapper, stageMapper,
                numberingRuleMapper, businessConfigMapper, reportViewMapper, tenantMemberMapper, userAccountMapper,
                loginLogMapper);

        List<Map<String, Object>> rows = service.deliveryWorkbenchRows("platform", "platform_operator",
                null, "high", null, null, null);

        assertEquals(1, rows.size());
        assertEquals(88L, rows.get(0).get("tenantId"));
        assertEquals("真实企业", rows.get(0).get("tenantName"));
        assertEquals("pending_training", rows.get(0).get("deliveryStatus"));
        assertEquals("failed", rows.get(0).get("initializationStatus"));
        assertEquals(100, rows.get(0).get("configurationCompletionPercent"));
        assertEquals("active_logged_in", rows.get(0).get("administratorStatus"));
        assertEquals("high", rows.get(0).get("riskStatus"));
        assertEquals("等待管理员培训", rows.get(0).get("recentOperation"));
        assertEquals(2L, rows.get(0).get("operatorUserId"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
    }

    /**
     * 创建平台交付状态服务测试实例，统一注入可控 Mapper 和权限服务。
     */
    private PlatformTenantDeliveryService deliveryService(TenantMapper tenantMapper,
                                                          PlatformTenantDeliveryStatusMapper statusMapper,
                                                          PlatformTenantDeliveryStatusHistoryMapper historyMapper,
                                                          AuditLogMapper auditLogMapper,
                                                          RbacPermissionService rbacPermissionService) {
        return new PlatformTenantDeliveryService(provider(tenantMapper), provider(statusMapper), provider(historyMapper),
                provider(auditLogMapper), rbacPermissionService);
    }

    /**
     * 创建包含初始化聚合依赖的交付状态服务测试实例。
     */
    private PlatformTenantDeliveryService deliveryService(TenantMapper tenantMapper,
                                                          PlatformTenantDeliveryStatusMapper statusMapper,
                                                          PlatformTenantDeliveryStatusHistoryMapper historyMapper,
                                                          AuditLogMapper auditLogMapper,
                                                          RbacPermissionService rbacPermissionService,
                                                          TenantInitializationStatusMapper initializationStatusMapper,
                                                          TenantDictionaryItemMapper dictionaryMapper,
                                                          TenantStageConfigMapper stageMapper,
                                                          TenantNumberingRuleMapper numberingRuleMapper,
                                                          TenantBusinessConfigMapper businessConfigMapper,
                                                          ReportViewMapper reportViewMapper,
                                                          TenantMemberMapper tenantMemberMapper,
                                                          UserAccountMapper userAccountMapper,
                                                          LoginLogMapper loginLogMapper) {
        return new PlatformTenantDeliveryService(provider(tenantMapper), provider(statusMapper), provider(historyMapper),
                provider(auditLogMapper), rbacPermissionService, provider(initializationStatusMapper),
                provider(dictionaryMapper), provider(stageMapper), provider(numberingRuleMapper),
                provider(businessConfigMapper), provider(reportViewMapper), provider(tenantMemberMapper),
                provider(userAccountMapper), provider(loginLogMapper));
    }

    /**
     * 构造返回固定依赖的 Provider，用于隔离 Spring 注入行为。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    /**
     * 构造测试用 Map，保持请求体表达简洁稳定。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
