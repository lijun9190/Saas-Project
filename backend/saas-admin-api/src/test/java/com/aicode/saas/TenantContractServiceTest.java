package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.ContractStatusHistoryMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.ContractStatusHistory;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.Quote;
import com.aicode.saas.service.TenantContractService;
import com.aicode.saas.service.TenantApprovalService;
import com.aicode.saas.service.TenantFieldRuleService;
import com.aicode.saas.service.TenantNumberingRuleService;
import com.aicode.saas.service.TenantCustomerObjectAccessService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;

/**
 * 租户合同服务测试，验证合同记录最小闭环和客户 360 反向归集。
 */
class TenantContractServiceTest {

    /**
     * 合同关联客户不可写时不得执行状态更新或高风险审批。
     */
    @Test
    void shouldRejectContractStatusOutsideCustomerWriteScope() {
        ContractMapper contractMapper = mock(ContractMapper.class);
        TenantCustomerObjectAccessService accessService = mock(TenantCustomerObjectAccessService.class);
        when(contractMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Contract(801L, 88L, 501L, 901L, null, "HT-1", "合同一", 1000L,
                        LocalDate.now(), LocalDate.now(), LocalDate.now().plusYears(1), "active", 10L));
        doThrow(new IllegalArgumentException("客户不存在或无权操作"))
                .when(accessService).requireWritableCustomer(88L, 30L, "member", 501L);
        TenantContractService service = new TenantContractService(missingProvider(), missingProvider(),
                missingProvider(), provider(contractMapper), missingProvider());
        service.setCustomerObjectAccessService(accessService);

        assertThrows(IllegalArgumentException.class,
                () -> service.updateContractStatus(88L, 30L, "member", 801L, "terminated"));

        verify(contractMapper, never()).update(isNull(), any(UpdateWrapper.class));
    }

    /**
     * 验证从赢单商机生成合同，并可关联已确认报价。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateContractFromWonOpportunityAndQuote() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        ContractStatusHistoryMapper statusHistoryMapper = mock(ContractStatusHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Opportunity(901L, 88L, 501L, "年度采购", 10L, 500000, "won", LocalDate.of(2026, 7, 1), null));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L, "合同客户", 10L, null, "陈总"));
        when(quoteMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Quote(701L, 88L, 901L, "Q-001", "年度报价", "confirmed", 500000L, 10L));
        TenantApprovalService approvalService = mock(TenantApprovalService.class);
        when(approvalService.startApproval(88L, 10L, "contract", null, "合同审批"))
                .thenReturn(map("id", 601L, "instanceStatus", "pending"));
        TenantContractService service = service(customerMapper, opportunityMapper, quoteMapper, contractMapper,
                auditLogMapper, approvalService, null, statusHistoryMapper);

        Map<String, Object> row = service.createContractFromOpportunity(88L, 10L, "tenant_admin", 901L,
                map("quoteId", 701L, "contractNo", "HT-2026-001", "contractName", "年度服务合同",
                        "signedDate", "2026-06-01", "effectiveDate", "2026-06-01", "expireDate", "2027-05-31",
                        "attachmentTemplateCode", "standard_service_contract"));

        assertEquals("HT-2026-001", row.get("contractNo"));
        assertEquals(500000L, row.get("amountCent"));
        assertEquals("pending_approval", row.get("contractStatus"));
        assertEquals(1, row.get("versionNo"));
        assertEquals("pending", row.get("approvalStatus"));
        assertEquals("standard_service_contract", row.get("attachmentTemplateCode"));
        verify(contractMapper).insert(any(Contract.class));
        verify(statusHistoryMapper).insert(any(ContractStatusHistory.class));
        verify(auditLogMapper).insert(any(AuditLog.class));
        verify(approvalService).startApproval(88L, 10L, "contract", null, "合同审批");
    }

    /**
     * 合同变更会基于来源合同创建新版本，并保留变更原因、审批状态和附件模板。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateContractChangeVersionWithReasonAndTemplate() {
        ContractMapper contractMapper = mock(ContractMapper.class);
        ContractStatusHistoryMapper statusHistoryMapper = mock(ContractStatusHistoryMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        when(contractMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                contract(801L, 88L, 501L, 901L, "HT-1", "合同一", "active", 1, null, "approved"));
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                contract(801L, 88L, 501L, 901L, "HT-1", "合同一", "active", 1, null, "approved"),
                contract(802L, 88L, 501L, 901L, "HT-1-BG", "合同一变更", "voided", 2, 801L, "approved")
        ));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "合同客户", 10L, null, "陈总"));
        TenantContractService service = service(customerMapper, null, null, contractMapper,
                mock(AuditLogMapper.class), null, null, statusHistoryMapper);

        Map<String, Object> row = service.createContractVersion(88L, 10L, "tenant_admin", 801L,
                map("changeType", "change", "contractNo", "HT-1-BG2", "contractName", "合同一变更二",
                        "changeReason", "增加服务范围", "attachmentTemplateCode", "change_agreement"));

        assertEquals(3, row.get("versionNo"));
        assertEquals(801L, row.get("sourceContractId"));
        assertEquals("change", row.get("changeType"));
        assertEquals("增加服务范围", row.get("changeReason"));
        assertEquals("change_agreement", row.get("attachmentTemplateCode"));
        verify(contractMapper).insert(any(Contract.class));
        verify(statusHistoryMapper).insert(any(ContractStatusHistory.class));
    }

    /**
     * 合同续签会创建来源合同的新版本，续签原因和新周期只作为站内合同记录留痕。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateRenewalContractVersion() {
        ContractMapper contractMapper = mock(ContractMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        when(contractMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                contract(801L, 88L, 501L, 901L, "HT-1", "合同一", "active", 1, null, "approved"));
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                contract(801L, 88L, 501L, 901L, "HT-1", "合同一", "active", 1, null, "approved")
        ));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "合同客户", 10L, null, "陈总"));
        TenantContractService service = service(customerMapper, null, null, contractMapper,
                mock(AuditLogMapper.class), null, null, mock(ContractStatusHistoryMapper.class));

        Map<String, Object> row = service.createContractVersion(88L, 10L, "tenant_admin", 801L,
                map("changeType", "renewal", "contractNo", "HT-1-R1", "contractName", "合同一续签",
                        "changeReason", "年度续约", "effectiveDate", "2027-06-01", "expireDate", "2028-05-31"));

        assertEquals("renewal", row.get("changeType"));
        assertEquals(2, row.get("versionNo"));
        assertEquals("年度续约", row.get("changeReason"));
        assertEquals(LocalDate.parse("2027-06-01"), row.get("effectiveDate"));
        assertEquals(LocalDate.parse("2028-05-31"), row.get("expireDate"));
        verify(contractMapper).insert(any(Contract.class));
    }

    /**
     * 终止和作废原因必须由后端写入状态历史，不能只改合同状态。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRecordTerminateAndVoidReasonsInStatusHistory() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        ContractStatusHistoryMapper statusHistoryMapper = mock(ContractStatusHistoryMapper.class);
        when(contractMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                contract(801L, 88L, 501L, 901L, "HT-1", "合同一", "active", 1, null, "approved"));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "合同客户", 10L, null, "陈总"));
        when(contractMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        TenantContractService service = service(customerMapper, null, null, contractMapper,
                mock(AuditLogMapper.class), null, null, statusHistoryMapper);

        Map<String, Object> row = service.updateContractStatus(88L, 10L, "tenant_admin", 801L,
                map("status", "terminated", "terminateReason", "客户主动终止"));

        assertEquals("terminated", row.get("contractStatus"));
        assertEquals("客户主动终止", row.get("terminateReason"));
        org.mockito.ArgumentCaptor<ContractStatusHistory> captor =
                org.mockito.ArgumentCaptor.forClass(ContractStatusHistory.class);
        verify(statusHistoryMapper).insert(captor.capture());
        assertEquals("terminated", captor.getValue().getToStatus());
        org.junit.jupiter.api.Assertions.assertTrue(captor.getValue().getChangeReason().contains("客户主动终止"));
    }

    /**
     * 验证合同创建会执行租户字段必填规则，避免前端绕过合同表单必填提示。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldValidateFieldRulesBeforeCreatingContract() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        TenantFieldRuleService fieldRuleService = mock(TenantFieldRuleService.class);
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Opportunity(901L, 88L, 501L, "年度采购", 10L, 500000, "won", LocalDate.of(2026, 7, 1), null));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L, "合同客户", 10L, null, "陈总"));
        org.mockito.Mockito.doThrow(new IllegalArgumentException("合同名称不能为空"))
                .when(fieldRuleService).validateRequiredFields(org.mockito.Mockito.eq(88L),
                        org.mockito.Mockito.eq("contract"), org.mockito.Mockito.eq("active"), org.mockito.Mockito.isNull(),
                        org.mockito.Mockito.eq("tenant_admin"), any(Map.class));
        TenantContractService service = new TenantContractService(provider(customerMapper), provider(opportunityMapper),
                missingProvider(), provider(contractMapper), missingProvider());
        service.setTenantFieldRuleService(fieldRuleService);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.createContractFromOpportunity(88L, 10L, "tenant_admin", 901L,
                        map("contractNo", "HT-2026-001")));

        assertEquals("合同名称不能为空", error.getMessage());
        verify(contractMapper, org.mockito.Mockito.never()).insert(any(Contract.class));
    }

    /**
     * 验证合同编号为空时按租户编号规则自动生成，编号失败时不会创建半成品合同。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldGenerateContractNumberBeforeCreatingContract() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        TenantNumberingRuleService numberingRuleService = mock(TenantNumberingRuleService.class);
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Opportunity(901L, 88L, 501L, "年度采购", 10L, 500000, "won", LocalDate.of(2026, 7, 1), null));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L, "合同客户", 10L, null, "陈总"));
        when(numberingRuleService.nextNumber(org.mockito.Mockito.eq(88L), org.mockito.Mockito.eq("contract"), any()))
                .thenReturn("HT2026060001");
        TenantContractService service = new TenantContractService(provider(customerMapper), provider(opportunityMapper),
                missingProvider(), provider(contractMapper), missingProvider());
        service.setTenantNumberingRuleService(numberingRuleService);

        Map<String, Object> row = service.createContractFromOpportunity(88L, 10L, "tenant_admin", 901L,
                map("contractName", "年度服务合同"));

        assertEquals("HT2026060001", row.get("contractNo"));
        verify(contractMapper).insert(any(Contract.class));
    }

    /**
     * 验证合同编号生成失败时立即中断创建，避免出现无编号或脏编号的半成品合同。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldNotCreateContractWhenNumberGenerationFails() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        TenantNumberingRuleService numberingRuleService = mock(TenantNumberingRuleService.class);
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Opportunity(901L, 88L, 501L, "年度采购", 10L, 500000, "won", LocalDate.of(2026, 7, 1), null));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L, "合同客户", 10L, null, "陈总"));
        when(numberingRuleService.nextNumber(org.mockito.Mockito.eq(88L), org.mockito.Mockito.eq("contract"), any()))
                .thenThrow(new IllegalStateException("编号生成失败"));
        TenantContractService service = new TenantContractService(provider(customerMapper), provider(opportunityMapper),
                missingProvider(), provider(contractMapper), missingProvider());
        service.setTenantNumberingRuleService(numberingRuleService);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.createContractFromOpportunity(88L, 10L, "tenant_admin", 901L,
                        map("contractName", "年度服务合同")));

        assertEquals("编号生成失败", error.getMessage());
        verify(contractMapper, org.mockito.Mockito.never()).insert(any(Contract.class));
    }

    /**
     * 验证合同列表按客户归属当前租户收敛。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListCustomerContractsWithinTenant() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L, "合同客户", 10L, null, "陈总"));
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                contract(801L, 88L, 501L, 901L, "HT-1", "合同一", "active", 1, null, "approved"),
                new Contract(802L, 99L, 501L, 901L, null, "HT-2", "外部合同", 1000L,
                        LocalDate.now(), LocalDate.now(), LocalDate.now().plusYears(1), "active", 10L)
        ));
        TenantContractService service = new TenantContractService(provider(customerMapper), missingProvider(),
                missingProvider(), provider(contractMapper), missingProvider());

        List<Map<String, Object>> rows = service.customerContracts(88L, 10L, "member", 501L);

        assertEquals(1, rows.size());
        assertEquals("HT-1", rows.get(0).get("contractNo"));
        assertEquals(1, rows.get(0).get("versionNo"));
        assertEquals("approved", rows.get(0).get("approvalStatus"));
    }

    /**
     * 验证作废合同只更新当前租户合同并写审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldVoidContractWithinTenant() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(contractMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Contract(801L, 88L, 501L, 901L, null, "HT-1", "合同一", 1000L,
                        LocalDate.now(), LocalDate.now(), LocalDate.now().plusYears(1), "active", 10L));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "合同客户", 10L, null, "陈总"));
        when(contractMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        TenantContractService service = new TenantContractService(provider(customerMapper), missingProvider(),
                missingProvider(), provider(contractMapper), provider(auditLogMapper));

        Map<String, Object> row = service.updateContractStatus(88L, 10L, "tenant_admin", 801L,
                map("status", "voided", "voidReason", "录入错误"));

        assertEquals("voided", row.get("contractStatus"));
        assertEquals("录入错误", row.get("voidReason"));
        verify(contractMapper).update(isNull(), any(UpdateWrapper.class));
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证装配审批服务后，合同作废先生成高风险审批单，不直接改合同终态。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSubmitApprovalBeforeVoidingContractWhenApprovalAvailable() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        TenantApprovalService approvalService = mock(TenantApprovalService.class);
        when(contractMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Contract(801L, 88L, 501L, 901L, null, "HT-1", "合同一", 1000L,
                        LocalDate.now(), LocalDate.now(), LocalDate.now().plusYears(1), "active", 10L));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "合同客户", 10L, null, "陈总"));
        when(approvalService.submitHighRiskAction(88L, 10L, "contract_void", 801L, "合同作废审批"))
                .thenReturn(map("id", 901L, "instanceStatus", "pending"));
        TenantContractService service = service(customerMapper, null, null, contractMapper,
                null, approvalService, null, mock(ContractStatusHistoryMapper.class));

        Map<String, Object> row = service.updateContractStatus(88L, 10L, "tenant_admin", 801L,
                map("status", "voided", "voidReason", "合同主体信息错误"));

        assertEquals("pending_void_approval", row.get("contractStatus"));
        assertEquals("pending", row.get("approvalStatus"));
        assertEquals("合同主体信息错误", row.get("voidReason"));
        assertEquals(901L, row.get("approvalInstanceId"));
        verify(approvalService).submitHighRiskAction(88L, 10L, "contract_void", 801L, "合同作废审批");
    }

    /**
     * 验证只有赢单商机能生成合同。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectContractFromOpenOpportunity() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Opportunity(901L, 88L, 501L, "推进中商机", 10L, 500000, "proposal", null, null));
        TenantContractService service = new TenantContractService(missingProvider(), provider(opportunityMapper),
                missingProvider(), missingProvider(), missingProvider());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.createContractFromOpportunity(88L, 10L, "tenant_admin", 901L, map("contractNo", "HT")));

        assertEquals("只有赢单商机才能生成合同", ex.getMessage());
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    private TenantContractService service(CustomerMapper customerMapper,
                                          OpportunityMapper opportunityMapper,
                                          QuoteMapper quoteMapper,
                                          ContractMapper contractMapper,
                                          AuditLogMapper auditLogMapper,
                                          TenantApprovalService approvalService,
                                          com.aicode.saas.service.TenantApprovalRuleService approvalRuleService,
                                          ContractStatusHistoryMapper statusHistoryMapper) {
        return new TenantContractService(
                customerMapper == null ? missingProvider() : provider(customerMapper),
                opportunityMapper == null ? missingProvider() : provider(opportunityMapper),
                quoteMapper == null ? missingProvider() : provider(quoteMapper),
                contractMapper == null ? missingProvider() : provider(contractMapper),
                auditLogMapper == null ? missingProvider() : provider(auditLogMapper),
                approvalService == null ? missingProvider() : provider(approvalService),
                approvalRuleService == null ? missingProvider() : provider(approvalRuleService),
                statusHistoryMapper == null ? missingProvider() : provider(statusHistoryMapper));
    }

    private Contract contract(Long id, Long tenantId, Long customerId, Long opportunityId, String contractNo,
                              String contractName, String status, Integer versionNo, Long sourceContractId,
                              String approvalStatus) {
        Contract contract = new Contract(id, tenantId, customerId, opportunityId, null, contractNo, contractName,
                1000L, LocalDate.now(), LocalDate.now(), LocalDate.now().plusYears(1), status, 10L,
                versionNo, sourceContractId, null, null, null, approvalStatus, "standard_contract");
        return contract;
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
