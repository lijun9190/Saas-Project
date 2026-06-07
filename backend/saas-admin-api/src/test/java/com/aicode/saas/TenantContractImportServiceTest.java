package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantContractImportService;
import com.aicode.saas.service.TenantImportPreviewService;
import com.aicode.saas.service.TenantNumberingRuleService;
import com.aicode.saas.service.TenantStageConfigService;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户合同导入服务测试，验证合同编号、客户关联、金额、状态和负责人校验边界。
 */
class TenantContractImportServiceTest {

    /**
     * 验证合同预检会识别客户关联、合同编号重复、负责人、状态和金额错误，且不写合同表。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewContractImportWithCustomerNumberOwnerStatusAndAmountErrorsWithoutWriting() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantStageConfigService stageConfigService = mock(TenantStageConfigService.class);
        TenantNumberingRuleService numberingRuleService = mock(TenantNumberingRuleService.class);
        String csv = "合同编号,客户编号,客户名称,合同类型,金额,开始日期,结束日期,状态,负责人,备注\n"
                + "HT-001,CUST-001,,new_sale,1200000,2026-01-01,2026-12-31,active,20,历史合同\n"
                + "HT-EXIST,CUST-001,,new_sale,1200000,2026-01-01,2026-12-31,active,20,编号重复\n"
                + "HT-AMB,,重名客户,new_sale,1200000,2026-01-01,2026-12-31,active,20,客户重名\n"
                + "HT-OWNER,CUST-001,,new_sale,1200000,2026-01-01,2026-12-31,active,999,负责人无效\n"
                + "HT-STATUS,CUST-001,,new_sale,1200000,2026-01-01,2026-12-31,unknown,20,状态无效\n"
                + "HT-AMOUNT,CUST-001,,new_sale,-1,2026-01-01,2026-12-31,active,20,金额无效\n";
        when(previewService.previewCsv(88L, "contract", map("content", csv))).thenReturn(basePreview(6, 6, 0));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Customer(501L, 88L, "CUST-001", "未来科技", 20L, null, null),
                new Customer(502L, 88L, "CUST-002", "重名客户", 20L, null, null),
                new Customer(503L, 88L, "CUST-003", "重名客户", 21L, null, null)
        ));
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Contract(801L, 88L, 501L, 901L, null, "HT-EXIST", "存量合同", 1000L,
                        LocalDate.now(), LocalDate.now(), LocalDate.now().plusYears(1), "active", 20L)
        ));
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenAnswer(invocation -> {
            QueryWrapper<?> query = invocation.getArgument(0);
            return query.getParamNameValuePairs().containsValue(999L)
                    ? null : new TenantMember(1L, 88L, 20L, "member");
        });
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售A", "a@example.com", "hash"));
        when(stageConfigService.stages(88L, "contract_status")).thenReturn(Arrays.asList(
                map("stageCode", "active", "enabled", true),
                map("stageCode", "expired", "enabled", true)
        ));
        TenantContractImportService service = new TenantContractImportService(provider(previewService),
                provider(customerMapper), provider(contractMapper), provider(memberMapper),
                provider(userAccountMapper), provider(numberingRuleService), provider(stageConfigService));

        Map<String, Object> result = service.previewContracts(88L, 10L, "tenant_admin", map("content", csv));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        List<Map<String, Object>> errors = (List<Map<String, Object>>) summary.get("rowErrors");

        assertEquals(false, result.get("imported"));
        assertEquals(6, summary.get("totalRows"));
        assertEquals(1, summary.get("validRows"));
        assertEquals(5, summary.get("errorRows"));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(3).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("合同编号已存在")));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(4).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("客户不存在或无法唯一关联")));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(5).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("负责人无效")));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(6).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("合同状态无效")));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(7).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("金额不能小于 0")));
        verify(contractMapper, never()).insert(any(Contract.class));
    }

    /**
     * 验证正式导入会为无编号合同生成编号，并只创建通过预检的合同。
     */
    @Test
    void shouldImportValidContractsAndGenerateMissingContractNumber() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantNumberingRuleService numberingRuleService = mock(TenantNumberingRuleService.class);
        TenantStageConfigService stageConfigService = mock(TenantStageConfigService.class);
        String csv = "合同编号,客户编号,合同类型,金额,开始日期,结束日期,状态,负责人,备注\n"
                + ",CUST-001,new_sale,1200000,2026-01-01,2026-12-31,active,20,历史合同\n"
                + "HT-EXIST,CUST-001,new_sale,1200000,2026-01-01,2026-12-31,active,20,重复合同\n";
        when(previewService.previewCsv(88L, "contract", map("content", csv))).thenReturn(basePreview(2, 2, 0));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Customer(501L, 88L, "CUST-001", "未来科技", 20L, null, null)
        ));
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Contract(801L, 88L, 501L, 901L, null, "HT-EXIST", "存量合同", 1000L,
                        LocalDate.now(), LocalDate.now(), LocalDate.now().plusYears(1), "active", 20L)
        ));
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售A", "a@example.com", "hash"));
        when(numberingRuleService.nextNumber(88L, "contract", LocalDate.of(2026, 1, 1))).thenReturn("HT2026010001");
        when(stageConfigService.stages(88L, "contract_status")).thenReturn(Collections.singletonList(
                map("stageCode", "active", "enabled", true)
        ));
        TenantContractImportService service = new TenantContractImportService(provider(previewService),
                provider(customerMapper), provider(contractMapper), provider(memberMapper),
                provider(userAccountMapper), provider(numberingRuleService), provider(stageConfigService));

        Map<String, Object> result = service.importContracts(88L, 10L, "tenant_admin", map("content", csv));

        assertEquals(true, result.get("imported"));
        assertEquals(1, result.get("createdCount"));
        assertEquals(1, result.get("errorRows"));
        ArgumentCaptor<Contract> contractCaptor = ArgumentCaptor.forClass(Contract.class);
        verify(contractMapper).insert(contractCaptor.capture());
        Contract created = contractCaptor.getValue();
        assertEquals(88L, created.getTenantId());
        assertEquals(501L, created.getCustomerId());
        assertEquals("HT2026010001", created.getContractNo());
        assertEquals("new_sale", created.getContractType());
        assertEquals(1200000L, created.getAmountCent());
        assertEquals(LocalDate.of(2026, 1, 1), created.getEffectiveDate());
        assertEquals(LocalDate.of(2026, 12, 31), created.getExpireDate());
        assertEquals("active", created.getContractStatus());
        assertEquals(20L, created.getOwnerUserId());
        assertEquals(10L, created.getCreatedByUserId());
        assertEquals("历史合同", created.getRemark());
    }

    /**
     * 验证普通成员不能为他人客户或他人负责人导入合同。
     */
    @Test
    void shouldRejectMemberImportingContractOutsideOwnCustomerAndOwnerScope() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantNumberingRuleService numberingRuleService = mock(TenantNumberingRuleService.class);
        TenantStageConfigService stageConfigService = mock(TenantStageConfigService.class);
        String csv = "合同编号,客户编号,合同类型,金额,开始日期,结束日期,状态,负责人\n"
                + "HT-001,CUST-002,new_sale,1200000,2026-01-01,2026-12-31,active,20\n";
        when(previewService.previewCsv(88L, "contract", map("content", csv))).thenReturn(basePreview(1, 1, 0));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Customer(502L, 88L, "CUST-002", "他人客户", 20L, null, null)
        ));
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "b@example.com", "hash"));
        when(stageConfigService.stages(88L, "contract_status")).thenReturn(Collections.singletonList(
                map("stageCode", "active", "enabled", true)
        ));
        TenantContractImportService service = new TenantContractImportService(provider(previewService),
                provider(customerMapper), provider(contractMapper), provider(memberMapper),
                provider(userAccountMapper), provider(numberingRuleService), provider(stageConfigService));

        Map<String, Object> result = service.importContracts(88L, 10L, "member", map("content", csv));

        assertEquals(0, result.get("createdCount"));
        assertEquals(1, result.get("errorRows"));
        verify(contractMapper, never()).insert(any(Contract.class));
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
                "recognizedFields", Arrays.asList("contractNo", "customerNo", "customerName", "contractType",
                        "amountCent", "startDate", "endDate", "status", "ownerUserId", "remark"),
                "headerErrors", Collections.emptyList(),
                "rowErrors", Collections.emptyList()
        ));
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
