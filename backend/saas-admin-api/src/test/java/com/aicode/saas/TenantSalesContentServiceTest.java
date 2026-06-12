package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.PlaybookChecklistMapper;
import com.aicode.saas.module.crm.mapper.PlaybookExecutionMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.mapper.SalesContentMapper;
import com.aicode.saas.module.crm.mapper.SalesContentUsageMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.SalesContent;
import com.aicode.saas.service.CrmDataScopeResolver;
import com.aicode.saas.service.TenantDataScopeService;
import com.aicode.saas.service.TenantSalesContentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 销售内容服务测试，覆盖租户绑定、敏感文本保护、角色推荐和对象数据范围。
 */
class TenantSalesContentServiceTest {
    private SalesContentMapper contentMapper;
    private CustomerMapper customerMapper;
    private TenantDataScopeService tenantDataScopeService;
    private TenantSalesContentService service;

    /**
     * 初始化内容服务测试替身，未参与当前用例的 Mapper 仍提供空 ObjectProvider。
     */
    @BeforeEach
    void setUp() {
        contentMapper = mock(SalesContentMapper.class);
        customerMapper = mock(CustomerMapper.class);
        tenantDataScopeService = mock(TenantDataScopeService.class);
        service = new TenantSalesContentService(
                provider(contentMapper),
                provider(mock(PlaybookChecklistMapper.class)),
                provider(mock(PlaybookExecutionMapper.class)),
                provider(mock(SalesContentUsageMapper.class)),
                provider(mock(LeadMapper.class)),
                provider(customerMapper),
                provider(mock(OpportunityMapper.class)),
                provider(mock(QuoteMapper.class)),
                provider(mock(ContractMapper.class)),
                provider(mock(TicketMapper.class)),
                provider(mock(AuditLogMapper.class)),
                mock(CrmDataScopeResolver.class),
                tenantDataScopeService);
    }

    /**
     * 验证新增内容始终使用登录态租户，忽略请求体中伪造的 tenantId。
     */
    @Test
    void shouldBindSavedContentToAuthenticatedTenant() {
        when(contentMapper.selectOne(any())).thenReturn(null);
        Map<String, Object> body = contentBody();
        body.put("tenantId", 999L);

        service.saveContent(7L, 11L, body);

        ArgumentCaptor<SalesContent> captor = ArgumentCaptor.forClass(SalesContent.class);
        verify(contentMapper).insert(captor.capture());
        assertEquals(7L, captor.getValue().getTenantId());
        assertEquals(11L, captor.getValue().getCreatedByUserId());
    }

    /**
     * 验证疑似 Token、连接串、本地路径或 storageKey 不能进入内容正文。
     */
    @Test
    void shouldRejectSensitiveContentBody() {
        Map<String, Object> body = contentBody();
        body.put("contentBody", "请使用 token=secret-value 完成操作");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.saveContent(7L, 11L, body));

        assertTrue(error.getMessage().contains("凭据"));
    }

    /**
     * 验证推荐同时匹配对象行业、阶段、客户类型和当前角色。
     */
    @Test
    void shouldRecommendOnlyMatchingContentForReadableCustomer() {
        Customer customer = new Customer(31L, 7L, "C-31", "示例客户", 11L, null, "联系人");
        customer.updateProfile("software", "east", "medium", "key", "active", "referral", null, "healthy");
        when(customerMapper.selectOne(any())).thenReturn(customer);
        when(tenantDataScopeService.canReadObject(7L, 11L, "member", "customer", 31L, 11L))
                .thenReturn(true);
        SalesContent matching = new SalesContent(1L, 7L, "talk_key", "talk", "重点客户沟通",
                "确认本季度目标", "software", "active", "key", "member", 1, 11L);
        SalesContent wrongRole = new SalesContent(2L, 7L, "talk_admin", "talk", "管理员说明",
                "仅管理员可见", "software", "active", "key", "admin", 2, 11L);
        when(contentMapper.selectList(any())).thenReturn(Arrays.asList(matching, wrongRole));

        List<Map<String, Object>> rows = service.recommendations(
                7L, 11L, "member", "customer", 31L, null);

        assertEquals(1, rows.size());
        assertEquals("talk_key", rows.get(0).get("contentCode"));
        assertTrue(String.valueOf(rows.get(0).get("recommendationReason")).contains("行业 software"));
        assertFalse(Boolean.TRUE.equals(rows.get(0).get("aiGenerated")));
    }

    /**
     * 验证对象无读取权限时在查询内容前直接拒绝，前端对象编号不能扩大数据范围。
     */
    @Test
    void shouldRejectRecommendationWhenCustomerIsOutsideDataScope() {
        Customer customer = new Customer(31L, 7L, "C-31", "受限客户", 99L, null, "联系人");
        when(customerMapper.selectOne(any())).thenReturn(customer);
        when(tenantDataScopeService.canReadObject(7L, 11L, "member", "customer", 31L, 99L))
                .thenReturn(false);

        assertThrows(IllegalArgumentException.class,
                () -> service.recommendations(7L, 11L, "member", "customer", 31L, null));
    }

    private Map<String, Object> contentBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("contentCode", "talk_standard");
        body.put("contentType", "talk");
        body.put("title", "标准沟通话术");
        body.put("contentBody", "确认客户目标和下一步计划");
        body.put("visibleRoles", new ArrayList<>(Arrays.asList("member", "admin")));
        return body;
    }

    /**
     * 创建只返回指定实例的 ObjectProvider，保持服务构造与生产装配一致。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
