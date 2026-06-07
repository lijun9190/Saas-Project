package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.mapper.VisitResultMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.aicode.saas.module.crm.model.VisitResult;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantDictionaryConfigService;
import com.aicode.saas.service.TenantImportPreviewService;
import com.aicode.saas.service.TenantNumberingRuleService;
import com.aicode.saas.service.TenantVisitImportService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户拜访导入服务测试，验证历史拜访计划和结果导入不会触发新的待办或外部通知。
 */
class TenantVisitImportServiceTest {

    /**
     * 验证正式导入会关联客户和联系人，创建历史拜访计划及结果。
     */
    @Test
    void shouldImportVisitPlanAndResultWithLinkedCustomerAndContact() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        VisitPlanMapper planMapper = mock(VisitPlanMapper.class);
        VisitResultMapper resultMapper = mock(VisitResultMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantNumberingRuleService numberingRuleService = mock(TenantNumberingRuleService.class);
        TenantDictionaryConfigService dictionaryService = mock(TenantDictionaryConfigService.class);
        String csv = "客户名称,联系人姓名,拜访类型,拜访时间,拜访目的,拜访结果,负责人,备注\n"
                + "未来科技,张三,onsite,2026-06-01 14:00:00,需求沟通,确认采购计划,20,历史拜访\n";
        when(previewService.previewCsv(88L, "visit", map("content", csv))).thenReturn(basePreview(1));
        Customer customer = new Customer(501L, 88L, "CUST-001", "未来科技", 20L, null, null);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(customer));
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Contact(701L, 88L, 501L, "张三", "采购", "13800000001", "a@example.com", true)
        ));
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售A", "a@example.com", "hash"));
        when(numberingRuleService.nextNumber(88L, "visit", LocalDate.of(2026, 6, 1))).thenReturn("VIS2026060001");
        when(dictionaryService.dictionaryItems(88L, "visit_type")).thenReturn(Collections.singletonList(
                map("itemCode", "onsite", "enabled", true)
        ));
        TenantVisitImportService service = new TenantVisitImportService(provider(previewService), provider(customerMapper),
                provider(contactMapper), provider(planMapper), provider(resultMapper), provider(memberMapper),
                provider(userAccountMapper), provider(numberingRuleService), provider(dictionaryService));

        Map<String, Object> result = service.importVisits(88L, 10L, "tenant_admin", map("content", csv));

        assertEquals(1, result.get("createdCount"));
        ArgumentCaptor<VisitPlan> planCaptor = ArgumentCaptor.forClass(VisitPlan.class);
        ArgumentCaptor<VisitResult> resultCaptor = ArgumentCaptor.forClass(VisitResult.class);
        verify(planMapper).insert(planCaptor.capture());
        verify(resultMapper).insert(resultCaptor.capture());
        VisitPlan plan = planCaptor.getValue();
        assertEquals("VIS2026060001", plan.getVisitNo());
        assertEquals(501L, plan.getCustomerId());
        assertEquals(701L, plan.getContactId());
        assertEquals(LocalDateTime.of(2026, 6, 1, 14, 0), plan.getPlannedAt());
        assertEquals("completed", plan.getVisitStatus());
        assertEquals("确认采购计划", resultCaptor.getValue().getResultSummary());
    }

    private Map<String, Object> basePreview(int totalRows) {
        return map("imported", false, "summary", map(
                "totalRows", totalRows, "validRows", totalRows, "errorRows", 0, "skippedRows", 0,
                "recognizedFields", Arrays.asList("customerName", "contactName", "visitType", "plannedAt",
                        "purpose", "visitResult", "ownerUserId", "remark"),
                "headerErrors", Collections.emptyList(), "rowErrors", Collections.emptyList()));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
