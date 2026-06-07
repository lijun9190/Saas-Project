package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.mapper.ReportViewMapper;
import com.aicode.saas.module.crm.mapper.TenantBusinessConfigMapper;
import com.aicode.saas.module.crm.mapper.TenantDictionaryItemMapper;
import com.aicode.saas.module.crm.mapper.TenantInitializationStatusMapper;
import com.aicode.saas.module.crm.mapper.TenantNumberingRuleMapper;
import com.aicode.saas.module.crm.mapper.TenantStageConfigMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.module.crm.model.TenantInitializationStatus;
import com.aicode.saas.module.rbac.mapper.RolePermissionMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PlatformTenantOpsChecklistService;
import com.aicode.saas.service.RbacPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台租户运维检查清单服务测试，验证平台侧只读输出检查项和处理建议。
 */
class PlatformTenantOpsChecklistServiceTest {

    /**
     * 验证运维检查清单覆盖初始化、配置、管理员、权限、容量和异常操作，且不泄露明细。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildReadOnlyOpsChecklistWithoutSensitiveDetails() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantInitializationStatusMapper initializationStatusMapper = mock(TenantInitializationStatusMapper.class);
        TenantDictionaryItemMapper dictionaryMapper = mock(TenantDictionaryItemMapper.class);
        TenantStageConfigMapper stageMapper = mock(TenantStageConfigMapper.class);
        TenantNumberingRuleMapper numberingRuleMapper = mock(TenantNumberingRuleMapper.class);
        TenantBusinessConfigMapper businessConfigMapper = mock(TenantBusinessConfigMapper.class);
        ReportViewMapper reportViewMapper = mock(ReportViewMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        RolePermissionMapper rolePermissionMapper = mock(RolePermissionMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "敏感企业名"));
        when(initializationStatusMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantInitializationStatus(1L, 88L, "v1", "failed", 3, 0,
                        "数据库密码错误 token=abc", "平台初始化")
        );
        when(dictionaryMapper.selectCount(any(QueryWrapper.class))).thenReturn(10L);
        when(stageMapper.selectCount(any(QueryWrapper.class))).thenReturn(8L);
        when(numberingRuleMapper.selectCount(any(QueryWrapper.class))).thenReturn(4L);
        when(businessConfigMapper.selectCount(any(QueryWrapper.class))).thenReturn(3L);
        when(reportViewMapper.selectCount(any(QueryWrapper.class))).thenReturn(1L);
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(1L);
        when(loginLogMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(rolePermissionMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(attachmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Attachment(1L, 88L, "contract", 1L, 10L,
                        "合同原件.pdf", "application/pdf", 640L * 1024L * 1024L,
                        "tenant/secret/file-a", 301L)
        ));
        when(auditLogMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L);
        PlatformTenantOpsChecklistService service = checklistService(tenantMapper, initializationStatusMapper,
                dictionaryMapper, stageMapper, numberingRuleMapper, businessConfigMapper, reportViewMapper,
                tenantMemberMapper, loginLogMapper, rolePermissionMapper, attachmentMapper, auditLogMapper,
                rbacPermissionService);

        List<Map<String, Object>> rows = service.tenantOpsChecklist("platform", "platform_operator", 88L);
        Map<String, Map<String, Object>> byCode = byCode(rows);

        assertEquals(6, rows.size());
        assertEquals("risk", byCode.get("initialization").get("status"));
        assertEquals("warning", byCode.get("default_config").get("status"));
        assertEquals("warning", byCode.get("administrator_login").get("status"));
        assertEquals("risk", byCode.get("key_permission").get("status"));
        assertEquals("warning", byCode.get("capacity").get("status"));
        assertEquals("warning", byCode.get("abnormal_operation").get("status"));
        for (Map<String, Object> row : rows) {
            assertEquals(true, row.containsKey("checkCode"));
            assertEquals(true, row.containsKey("impact"));
            assertEquals(true, row.containsKey("suggestedAction"));
            assertEquals(true, row.containsKey("lastCheckedAt"));
        }
        String responseText = String.valueOf(rows);
        assertFalse(responseText.contains("敏感企业名"));
        assertFalse(responseText.contains("数据库密码错误"));
        assertFalse(responseText.contains("token=abc"));
        assertFalse(responseText.contains("合同原件.pdf"));
        assertFalse(responseText.contains("tenant/secret"));
        assertFalse(responseText.contains("customerName"));
        assertFalse(responseText.contains("contractNo"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
    }

    /**
     * 验证租户侧用户不能读取平台运维检查清单。
     */
    @Test
    void shouldRejectTenantScopeBeforeQueryingOpsChecklist() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformTenantOpsChecklistService service = checklistService(tenantMapper,
                mock(TenantInitializationStatusMapper.class), mock(TenantDictionaryItemMapper.class),
                mock(TenantStageConfigMapper.class), mock(TenantNumberingRuleMapper.class),
                mock(TenantBusinessConfigMapper.class), mock(ReportViewMapper.class), mock(TenantMemberMapper.class),
                mock(LoginLogMapper.class), mock(RolePermissionMapper.class), mock(AttachmentMapper.class),
                mock(AuditLogMapper.class), rbacPermissionService);

        assertThrows(AccessDeniedException.class,
                () -> service.tenantOpsChecklist("tenant", "owner", 88L));

        verify(tenantMapper, never()).selectById(any());
        verify(rbacPermissionService, never()).requirePermission(any(), any(), any());
    }

    /**
     * 按检查编码索引检查项，便于断言各项状态。
     */
    private Map<String, Map<String, Object>> byCode(List<Map<String, Object>> rows) {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            result.put(String.valueOf(row.get("checkCode")), row);
        }
        return result;
    }

    /**
     * 创建运维检查清单服务测试实例，统一注入可控 Mapper 和权限服务。
     */
    private PlatformTenantOpsChecklistService checklistService(TenantMapper tenantMapper,
                                                               TenantInitializationStatusMapper initializationStatusMapper,
                                                               TenantDictionaryItemMapper dictionaryMapper,
                                                               TenantStageConfigMapper stageMapper,
                                                               TenantNumberingRuleMapper numberingRuleMapper,
                                                               TenantBusinessConfigMapper businessConfigMapper,
                                                               ReportViewMapper reportViewMapper,
                                                               TenantMemberMapper tenantMemberMapper,
                                                               LoginLogMapper loginLogMapper,
                                                               RolePermissionMapper rolePermissionMapper,
                                                               AttachmentMapper attachmentMapper,
                                                               AuditLogMapper auditLogMapper,
                                                               RbacPermissionService rbacPermissionService) {
        return new PlatformTenantOpsChecklistService(provider(tenantMapper), provider(initializationStatusMapper),
                provider(dictionaryMapper), provider(stageMapper), provider(numberingRuleMapper),
                provider(businessConfigMapper), provider(reportViewMapper), provider(tenantMemberMapper),
                provider(loginLogMapper), provider(rolePermissionMapper), provider(attachmentMapper),
                provider(auditLogMapper), rbacPermissionService);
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
}
