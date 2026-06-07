package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantImportPreviewService;
import com.aicode.saas.service.TenantOpportunityImportService;
import com.aicode.saas.service.TenantSalesProcessService;
import com.aicode.saas.service.TenantSalesProcessService.SalesStageDefinition;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户商机导入服务测试，验证商机 CSV 的客户关联、销售阶段、负责人和金额校验边界。
 */
class TenantOpportunityImportServiceTest {

    /**
     * 验证商机预检会识别客户唯一关联、负责人有效性、销售阶段和金额错误，且不写商机表。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewOpportunityImportWithCustomerOwnerStageAndAmountErrorsWithoutWriting() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantSalesProcessService salesProcessService = mock(TenantSalesProcessService.class);
        String csv = "商机名称,客户编号,客户名称,负责人,管道,阶段,金额,预计成交日期,来源,备注\n"
                + "CRM升级,CUST-001,,20,default,proposal,1200000,2026-06-30,manual,历史商机\n"
                + "重名商机,,重名客户,20,default,proposal,500000,2026-07-01,manual,客户重名\n"
                + "负责人异常,CUST-001,,999,default,proposal,500000,2026-07-01,manual,负责人无效\n"
                + "阶段异常,CUST-001,,20,default,unknown,500000,2026-07-01,manual,阶段无效\n"
                + "金额异常,CUST-001,,20,default,proposal,-1,2026-07-01,manual,金额无效\n";
        when(previewService.previewCsv(88L, "opportunity", map("content", csv))).thenReturn(basePreview(5, 5, 0));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Customer(501L, 88L, "CUST-001", "未来科技", 20L, null, null),
                new Customer(502L, 88L, "CUST-002", "重名客户", 20L, null, null),
                new Customer(503L, 88L, "CUST-003", "重名客户", 21L, null, null),
                new Customer(601L, 99L, "CUST-999", "外部客户", 20L, null, null)
        ));
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenAnswer(invocation -> {
            QueryWrapper<?> query = invocation.getArgument(0);
            return query.getParamNameValuePairs().containsValue(999L)
                    ? null : new TenantMember(1L, 88L, 20L, "member");
        });
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售A", "a@example.com", "hash"));
        when(salesProcessService.normalizePipelineCode(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(salesProcessService.normalizeStage(eq(88L), eq("default"), eq("proposal")))
                .thenReturn(new SalesStageDefinition("proposal", "报价方案", "open"));
        when(salesProcessService.normalizeStage(eq(88L), eq("default"), eq("unknown")))
                .thenThrow(new IllegalArgumentException("商机阶段不属于当前销售流程"));
        TenantOpportunityImportService service = new TenantOpportunityImportService(provider(previewService),
                provider(customerMapper), provider(opportunityMapper), provider(memberMapper),
                provider(userAccountMapper), provider(salesProcessService));

        Map<String, Object> result = service.previewOpportunities(88L, 10L, "tenant_admin", map("content", csv));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        List<Map<String, Object>> errors = (List<Map<String, Object>>) summary.get("rowErrors");

        assertEquals(false, result.get("imported"));
        assertEquals(5, summary.get("totalRows"));
        assertEquals(1, summary.get("validRows"));
        assertEquals(4, summary.get("errorRows"));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(3).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("客户不存在或无法唯一关联")));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(4).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("负责人无效")));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(5).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("当前销售流程")));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(6).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("金额不能小于 0")));
        verify(opportunityMapper, never()).insert(any(Opportunity.class));
    }

    /**
     * 验证正式导入只创建客户、阶段、负责人和金额均通过校验的商机，并保留来源和备注。
     */
    @Test
    void shouldImportOnlyValidOpportunitiesAndKeepImportProfile() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantSalesProcessService salesProcessService = mock(TenantSalesProcessService.class);
        String csv = "商机名称,客户编号,客户名称,负责人,管道,阶段,金额,预计成交日期,来源,备注\n"
                + "CRM升级,CUST-001,,20,default,proposal,1200000,2026-06-30,manual,历史商机\n"
                + "未知客户,NO-SUCH,,20,default,proposal,1200000,2026-06-30,manual,客户不存在\n";
        when(previewService.previewCsv(88L, "opportunity", map("content", csv))).thenReturn(basePreview(2, 2, 0));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Customer(501L, 88L, "CUST-001", "未来科技", 20L, null, null)
        ));
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售A", "a@example.com", "hash"));
        when(salesProcessService.normalizePipelineCode(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(salesProcessService.normalizeStage(eq(88L), eq("default"), eq("proposal")))
                .thenReturn(new SalesStageDefinition("proposal", "报价方案", "open"));
        TenantOpportunityImportService service = new TenantOpportunityImportService(provider(previewService),
                provider(customerMapper), provider(opportunityMapper), provider(memberMapper),
                provider(userAccountMapper), provider(salesProcessService));

        Map<String, Object> result = service.importOpportunities(88L, 10L, "tenant_admin", map("content", csv));

        assertEquals(true, result.get("imported"));
        assertEquals(1, result.get("createdCount"));
        assertEquals(1, result.get("errorRows"));
        ArgumentCaptor<Opportunity> opportunityCaptor = ArgumentCaptor.forClass(Opportunity.class);
        verify(opportunityMapper).insert(opportunityCaptor.capture());
        Opportunity created = opportunityCaptor.getValue();
        assertEquals(88L, created.getTenantId());
        assertEquals(501L, created.getCustomerId());
        assertEquals("CRM升级", created.getName());
        assertEquals(20L, created.getOwnerUserId());
        assertEquals(1200000, created.getAmountCent());
        assertEquals("default", created.getPipelineCode());
        assertEquals("proposal", created.getStage());
        assertEquals(LocalDate.of(2026, 6, 30), created.getExpectedCloseDate());
        assertEquals("manual", created.getSource());
        assertEquals("历史商机", created.getRemark());
    }

    /**
     * 验证普通成员不能通过导入给他人客户或他人负责人创建商机，避免绕过 CRM 数据范围。
     */
    @Test
    void shouldRejectMemberImportingOpportunityOutsideOwnCustomerAndOwnerScope() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantSalesProcessService salesProcessService = mock(TenantSalesProcessService.class);
        String csv = "商机名称,客户编号,负责人,管道,阶段,金额\n"
                + "越权商机,CUST-002,20,default,proposal,1200000\n";
        when(previewService.previewCsv(88L, "opportunity", map("content", csv))).thenReturn(basePreview(1, 1, 0));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Customer(502L, 88L, "CUST-002", "他人客户", 20L, null, null)
        ));
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "b@example.com", "hash"));
        when(salesProcessService.normalizePipelineCode(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(salesProcessService.normalizeStage(eq(88L), eq("default"), eq("proposal")))
                .thenReturn(new SalesStageDefinition("proposal", "报价方案", "open"));
        TenantOpportunityImportService service = new TenantOpportunityImportService(provider(previewService),
                provider(customerMapper), provider(opportunityMapper), provider(memberMapper),
                provider(userAccountMapper), provider(salesProcessService));

        Map<String, Object> result = service.importOpportunities(88L, 10L, "member", map("content", csv));

        assertEquals(0, result.get("createdCount"));
        assertEquals(1, result.get("errorRows"));
        verify(opportunityMapper, never()).insert(any(Opportunity.class));
    }

    /**
     * 构造基础通用预检结果，业务导入服务会在此基础上追加行级校验。
     */
    private Map<String, Object> basePreview(int totalRows, int validRows, int errorRows) {
        return map("imported", false, "summary", map(
                "totalRows", totalRows,
                "validRows", validRows,
                "errorRows", errorRows,
                "skippedRows", 0,
                "recognizedFields", Arrays.asList("name", "customerNo", "customerName", "ownerUserId",
                        "pipelineCode", "stage", "amountCent", "expectedCloseDate", "source", "remark"),
                "headerErrors", Collections.emptyList(),
                "rowErrors", Collections.emptyList()
        ));
    }

    /**
     * 构造可返回指定 Bean 的 ObjectProvider，贴近服务构造器的依赖注入方式。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    /**
     * 按顺序构造测试入参，保持用例里的业务字段更容易阅读。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
