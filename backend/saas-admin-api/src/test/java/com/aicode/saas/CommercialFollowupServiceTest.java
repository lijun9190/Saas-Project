package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.CommercialFollowupMapper;
import com.aicode.saas.module.billing.model.CommercialFollowup;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.CommercialFollowupService;
import com.aicode.saas.service.RbacPermissionService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 商业跟进服务测试，验证平台侧订阅、报价、折扣和待确认事项跟进不进入租户 CRM 跟进。
 */
class CommercialFollowupServiceTest {

    /**
     * 验证平台商务可记录订阅跟进、报价沟通、折扣原因、待确认事项和下一步跟进时间。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreatePlatformCommercialFollowupWithQuoteDiscountAndNextStep() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        CommercialFollowupMapper followupMapper = mock(CommercialFollowupMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "星河科技"));
        CommercialFollowupService service = service(tenantMapper, followupMapper, auditLogMapper, rbacPermissionService);

        Map<String, Object> row = service.createFollowup(7L, "platform", "platform_operator", map(
                "tenantId", 88L,
                "subscriptionId", 31L,
                "followupType", "subscription_followup",
                "content", "沟通增长版年度订阅续约范围",
                "quoteCommunication", "报价为年度增长版 199900 分，需商务确认",
                "discountReason", "老客户续约保留历史折扣",
                "pendingItems", "客户确认采购流程和合同周期",
                "nextFollowAt", "2026-06-10T10:00:00"
        ));

        assertEquals(88L, row.get("tenantId"));
        assertEquals(31L, row.get("subscriptionId"));
        assertEquals("subscription_followup", row.get("followupType"));
        assertEquals("客户确认采购流程和合同周期", row.get("pendingItems"));
        assertEquals(LocalDateTime.parse("2026-06-10T10:00:00"), row.get("nextFollowAt"));
        assertEquals("pending", row.get("todoStatus"));
        assertEquals(true, row.get("platformSide"));
        assertEquals(false, row.get("crmFollowTaskCreated"));
        assertFalse(row.containsKey("customerFollowId"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");

        ArgumentCaptor<CommercialFollowup> followupCaptor = ArgumentCaptor.forClass(CommercialFollowup.class);
        verify(followupMapper).insert(followupCaptor.capture());
        CommercialFollowup followup = followupCaptor.getValue();
        assertEquals(88L, followup.getTenantId());
        assertEquals(31L, followup.getSubscriptionId());
        assertEquals("老客户续约保留历史折扣", followup.getDiscountReason());
        assertEquals("pending", followup.getTodoStatus());

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("commercial_followup.created", auditCaptor.getValue().getAction());
        assertEquals("commercial_followup", auditCaptor.getValue().getObjectType());
        assertFalse(auditCaptor.getValue().getDetail().contains("password"));
        assertFalse(auditCaptor.getValue().getDetail().contains("token"));
    }

    /**
     * 验证商业跟进内容保存前拒绝密码、Token、密钥、收款凭据和外部支付信息。
     */
    @Test
    void shouldRejectSensitiveCredentialsAndExternalPaymentInfoBeforePersisting() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "星河科技"));
        CommercialFollowupService service = service(tenantMapper, mock(CommercialFollowupMapper.class),
                mock(AuditLogMapper.class), mock(RbacPermissionService.class));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.createFollowup(7L, "platform", "platform_operator", map(
                        "tenantId", 88L,
                        "followupType", "quote_communication",
                        "content", "客户发来 token 和外部支付信息，等待处理"
                )));

        assertEquals("商业跟进内容不能保存密码、Token、密钥、收款凭据或外部支付信息", exception.getMessage());
    }

    /**
     * 验证到期和超限触发项可生成平台侧商业跟进待办，不进入租户 CRM 待办表。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreatePlatformTodoForExpiryAndOverLimitTriggers() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        CommercialFollowupMapper followupMapper = mock(CommercialFollowupMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "星河科技"));
        CommercialFollowupService service = service(tenantMapper, followupMapper,
                mock(AuditLogMapper.class), mock(RbacPermissionService.class));

        Map<String, Object> row = service.createTriggeredTodo(7L, "platform", "platform_operator", map(
                "tenantId", 88L,
                "triggerType", "usage_over_limit",
                "sourceId", 501L,
                "pendingItems", "客户数超限，跟进升级套餐或短期豁免",
                "nextFollowAt", "2026-06-09T09:30:00"
        ));

        assertEquals("usage_over_limit", row.get("sourceType"));
        assertEquals(501L, row.get("sourceId"));
        assertEquals("pending", row.get("todoStatus"));
        assertEquals(true, row.get("platformSide"));
        assertEquals(false, row.get("crmFollowTaskCreated"));
        ArgumentCaptor<CommercialFollowup> followupCaptor = ArgumentCaptor.forClass(CommercialFollowup.class);
        verify(followupMapper).insert(followupCaptor.capture());
        assertEquals("usage_over_limit", followupCaptor.getValue().getSourceType());
        assertEquals("pending", followupCaptor.getValue().getTodoStatus());
    }

    private CommercialFollowupService service(TenantMapper tenantMapper,
                                              CommercialFollowupMapper followupMapper,
                                              AuditLogMapper auditLogMapper,
                                              RbacPermissionService rbacPermissionService) {
        return new CommercialFollowupService(provider(tenantMapper), provider(followupMapper),
                provider(auditLogMapper), rbacPermissionService);
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
