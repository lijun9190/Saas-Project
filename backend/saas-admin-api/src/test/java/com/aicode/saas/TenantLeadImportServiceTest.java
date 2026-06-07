package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.PlanEntitlementService;
import com.aicode.saas.service.TenantAutomationExecutionService;
import com.aicode.saas.service.TenantImportPreviewService;
import com.aicode.saas.service.TenantLeadImportService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户线索导入服务测试，验证导入中心线索 CSV 的业务预检、去重、分配策略和自动化触发边界。
 */
class TenantLeadImportServiceTest {

    /**
     * 验证线索导入预检会叠加租户内重复线索、负责人有效性和空负责人分配策略错误，且不写线索表。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewLeadImportWithDuplicateOwnerAndAssignmentErrorsWithoutWriting() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        String csv = "线索姓名,公司,来源,手机号,邮箱,负责人,备注\n"
                + "新线索,星河软件,web_form,13800000002,new@example.com,20,官网咨询\n"
                + "已有线索,旧公司,web_form,13800000001,dup@example.com,20,重复线索\n"
                + "负责人异常,异常公司,web_form,13800000003,owner@example.com,999,负责人无效\n"
                + "待分配,未指定公司,web_form,13800000004,pool@example.com,,未选择策略\n";
        Lead existing = new Lead(301L, 88L, "已有线索", "manual", 10L);
        existing.updateContactInfo("13800000001", "dup@example.com");
        when(previewService.previewCsv(88L, "lead", map("content", csv))).thenReturn(basePreview(4, 4, 0));
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(existing));
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenAnswer(invocation -> {
            QueryWrapper<?> query = invocation.getArgument(0);
            return query.getParamNameValuePairs().containsValue(999L)
                    ? null : new TenantMember(1L, 88L, 20L, "member");
        });
        TenantLeadImportService service = new TenantLeadImportService(provider(previewService),
                provider(leadMapper), provider(memberMapper), provider(mock(PlanEntitlementService.class)),
                provider(mock(TenantAutomationExecutionService.class)));

        Map<String, Object> result = service.previewLeads(88L, 10L, "tenant_admin", map("content", csv));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        List<Map<String, Object>> errors = (List<Map<String, Object>>) summary.get("rowErrors");

        assertEquals(false, result.get("imported"));
        assertEquals(4, summary.get("totalRows"));
        assertEquals(1, summary.get("validRows"));
        assertEquals(3, summary.get("errorRows"));
        assertEquals(1, summary.get("duplicateRows"));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(3).equals(error.get("lineNumber"))
                && Boolean.TRUE.equals(error.get("duplicate"))
                && String.valueOf(error.get("reason")).contains("重复线索")));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(4).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("负责人无效")));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(5).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("分配策略")));
        verify(leadMapper, never()).insert(any(Lead.class));
    }

    /**
     * 验证正式导入只创建通过预检的非重复线索，空负责人按自动分配策略触发一次线索创建自动化。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldImportValidNonDuplicateLeadsAndTriggerAutomationForAutoStrategy() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        TenantAutomationExecutionService automationExecutionService = mock(TenantAutomationExecutionService.class);
        String csv = "线索姓名,公司,来源,手机号,邮箱,负责人,备注\n"
                + "新线索,星河软件,web_form,13800000002,new@example.com,,官网咨询\n"
                + "已有线索,旧公司,web_form,13800000001,old@example.com,,重复历史\n"
                + "本批重复,重复公司,web_form,13800000003,batch@example.com,,首条\n"
                + "本批重复,重复公司二,web_form,13800000004,batch2@example.com,,重复名\n";
        when(previewService.previewCsv(88L, "lead", map("content", csv, "assignmentStrategy", "auto")))
                .thenReturn(basePreview(4, 4, 0));
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Lead(301L, 88L, "已有线索", "manual", 10L)
        ));
        AtomicLong leadId = new AtomicLong(600L);
        doAnswer(invocation -> {
            Lead lead = invocation.getArgument(0);
            setLeadId(lead, leadId.incrementAndGet());
            return 1;
        }).when(leadMapper).insert(any(Lead.class));
        TenantLeadImportService service = new TenantLeadImportService(provider(previewService),
                provider(leadMapper), provider(memberMapper), provider(entitlementService),
                provider(automationExecutionService));

        Map<String, Object> result = service.importLeads(88L, 10L, "tenant_admin",
                map("content", csv, "assignmentStrategy", "auto"));

        assertEquals(true, result.get("imported"));
        assertEquals(2, result.get("createdCount"));
        assertEquals(2, result.get("skippedDuplicateCount"));
        assertEquals(0, result.get("errorRows"));
        assertEquals(2, result.get("automationTriggeredCount"));
        verify(entitlementService).ensureLeadCapacity(88L, 2);
        ArgumentCaptor<Lead> leadCaptor = ArgumentCaptor.forClass(Lead.class);
        verify(leadMapper, org.mockito.Mockito.times(2)).insert(leadCaptor.capture());
        Lead created = leadCaptor.getAllValues().get(0);
        assertEquals(88L, created.getTenantId());
        assertEquals("新线索", created.getName());
        assertEquals("星河软件", created.getCompany());
        assertEquals("官网咨询", created.getRemark());
        assertEquals(null, created.getOwnerUserId());
        verify(automationExecutionService, org.mockito.Mockito.times(2))
                .executeLeadCreated(org.mockito.ArgumentMatchers.eq(88L),
                        org.mockito.ArgumentMatchers.eq(10L), any(Lead.class));
    }

    /**
     * 验证普通成员导入线索时不能通过负责人字段把线索写给其他成员，避免绕过 CRM 数据范围。
     */
    @Test
    void shouldRejectMemberImportingLeadToAnotherOwner() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        String csv = "线索姓名,公司,来源,手机号,邮箱,负责人,备注\n"
                + "越权线索,星河软件,web_form,13800000002,new@example.com,20,越权导入\n";
        when(previewService.previewCsv(88L, "lead", map("content", csv))).thenReturn(basePreview(1, 1, 0));
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 20L, "member"));
        TenantLeadImportService service = new TenantLeadImportService(provider(previewService),
                provider(leadMapper), provider(memberMapper), provider(mock(PlanEntitlementService.class)),
                provider(mock(TenantAutomationExecutionService.class)));

        Map<String, Object> result = service.importLeads(88L, 10L, "member", map("content", csv));

        assertEquals(0, result.get("createdCount"));
        assertEquals(1, result.get("errorRows"));
        verify(leadMapper, never()).insert(any(Lead.class));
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
                "recognizedFields", Arrays.asList("name", "company", "source", "phone",
                        "email", "ownerUserId", "remark"),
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
     * 反射写入自增编号，模拟 MyBatis-Plus 插入后回填主键的行为。
     */
    private void setLeadId(Lead lead, Long id) throws Exception {
        Field field = Lead.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(lead, id);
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
