package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.Quote;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户合同服务，负责从赢单商机生成合同和合同状态维护。
 */
@Service
public class TenantContractService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<QuoteMapper> quoteMapperProvider;
    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<TenantApprovalService> tenantApprovalServiceProvider;
    private final ObjectProvider<TenantApprovalRuleService> tenantApprovalRuleServiceProvider;
    private TenantFieldRuleService tenantFieldRuleService;
    private TenantNumberingRuleService tenantNumberingRuleService;
    private TenantCustomerObjectAccessService customerObjectAccessService;

    /**
     * 注入合同服务依赖，合同写入始终绑定当前租户和赢单商机。
     */
    @Autowired
    public TenantContractService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                 ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                 ObjectProvider<QuoteMapper> quoteMapperProvider,
                                 ObjectProvider<ContractMapper> contractMapperProvider,
                                 ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                 ObjectProvider<TenantApprovalService> tenantApprovalServiceProvider,
                                 ObjectProvider<TenantApprovalRuleService> tenantApprovalRuleServiceProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.quoteMapperProvider = quoteMapperProvider;
        this.contractMapperProvider = contractMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.tenantApprovalServiceProvider = tenantApprovalServiceProvider;
        this.tenantApprovalRuleServiceProvider = tenantApprovalRuleServiceProvider;
    }

    /**
     * 兼容旧调用方的构造入口，未注入审批服务时合同保持原有直接生效逻辑。
     */
    public TenantContractService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                 ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                 ObjectProvider<QuoteMapper> quoteMapperProvider,
                                 ObjectProvider<ContractMapper> contractMapperProvider,
                                 ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this(customerMapperProvider, opportunityMapperProvider, quoteMapperProvider, contractMapperProvider,
                auditLogMapperProvider, null, null);
    }

    /**
     * 兼容已接入审批服务但尚未接入审批规则的构造入口。
     */
    public TenantContractService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                 ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                 ObjectProvider<QuoteMapper> quoteMapperProvider,
                                 ObjectProvider<ContractMapper> contractMapperProvider,
                                 ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                 ObjectProvider<TenantApprovalService> tenantApprovalServiceProvider) {
        this(customerMapperProvider, opportunityMapperProvider, quoteMapperProvider, contractMapperProvider,
                auditLogMapperProvider, tenantApprovalServiceProvider, null);
    }

    /**
     * 注入字段规则服务，用于合同创建前执行租户表单必填校验。
     */
    @Autowired(required = false)
    public void setTenantFieldRuleService(TenantFieldRuleService tenantFieldRuleService) {
        this.tenantFieldRuleService = tenantFieldRuleService;
    }

    /**
     * 注入编号规则服务，用于合同编号缺失时按租户规则自动生成。
     */
    @Autowired(required = false)
    public void setTenantNumberingRuleService(TenantNumberingRuleService tenantNumberingRuleService) {
        this.tenantNumberingRuleService = tenantNumberingRuleService;
    }

    /**
     * 注入统一客户对象访问服务，合同创建、读取和状态变更继承客户权限。
     */
    @Autowired(required = false)
    public void setCustomerObjectAccessService(TenantCustomerObjectAccessService customerObjectAccessService) {
        this.customerObjectAccessService = customerObjectAccessService;
    }

    /**
     * 从赢单商机生成合同，合同金额优先取确认报价金额，其次取商机金额。
     */
    public Map<String, Object> createContractFromOpportunity(Long tenantId, Long actorUserId, String roleCode,
                                                             Long opportunityId, Map<String, Object> body) {
        Opportunity opportunity = requireOpportunityMapper().selectOne(new QueryWrapper<Opportunity>()
                .eq("tenant_id", tenantId)
                .eq("id", opportunityId));
        if (opportunity == null) {
            throw new IllegalArgumentException("商机不存在或不属于当前企业");
        }
        if (!"won".equals(opportunity.getStage()) && !"won".equals(opportunity.getStatus())) {
            throw new IllegalArgumentException("只有赢单商机才能生成合同");
        }
        loadWritableCustomer(tenantId, opportunity.getCustomerId(), actorUserId, roleCode);
        Long quoteId = optionalLong(body.get("quoteId"));
        Quote quote = quoteId == null ? null : loadConfirmedQuote(tenantId, opportunityId, quoteId);
        long amountCent = quote == null ? safeLong(opportunity.getAmountCent()) : quote.getTotalAmountCent();
        Map<String, Object> approvalDecision = contractApprovalDecision(tenantId, amountCent);
        boolean approvalRequired = optionalApprovalService() != null
                && Boolean.TRUE.equals(approvalDecision.get("approvalRequired"));
        String contractNo = optionalString(body.get("contractNo"), null);
        if (contractNo == null) {
            contractNo = nextBusinessNumber(tenantId, "contract");
        }
        contractNo = stringValue(contractNo, "合同编号不能为空");
        Map<String, Object> effectiveBody = new LinkedHashMap<>(body);
        effectiveBody.put("contractNo", contractNo);
        validateFieldRules(tenantId, approvalRequired ? "pending_approval" : "active", roleCode, effectiveBody);
        Contract contract = new Contract(null, tenantId, opportunity.getCustomerId(), opportunityId, quoteId,
                contractNo,
                optionalString(body.get("contractName"), opportunity.getName() + "合同"),
                amountCent,
                optionalDate(body.get("signedDate")),
                optionalDate(body.get("effectiveDate")),
                optionalDate(body.get("expireDate")),
                approvalRequired ? "pending_approval" : "active",
                actorUserId);
        requireContractMapper().insert(contract);
        writeAudit(tenantId, actorUserId, "contract.created", "商机 " + opportunityId + " 生成合同 " + contract.getContractNo());
        Map<String, Object> row = contractRow(contract);
        row.put("approvalRequired", approvalRequired);
        row.put("approvalTriggerReason", approvalDecision.get("triggerReason"));
        TenantApprovalService approvalService = optionalApprovalService();
        if (approvalService != null && approvalRequired) {
            Map<String, Object> approval = approvalService.startApproval(tenantId, actorUserId,
                    "contract", contract.getId(), "合同审批");
            row.put("approvalInstanceId", approval.get("id"));
            row.put("approvalStatus", approval.get("instanceStatus"));
        } else if (approvalService != null) {
            row.put("approvalStatus", "auto_approved");
        }
        return row;
    }

    /**
     * 查询客户合同列表，普通成员只能读取本人负责客户的合同。
     */
    public List<Map<String, Object>> customerContracts(Long tenantId, Long currentUserId, String roleCode, Long customerId) {
        loadReadableCustomer(tenantId, customerId, currentUserId, roleCode);
        List<Contract> contracts = requireContractMapper().selectList(new QueryWrapper<Contract>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (contracts == null) {
            return rows;
        }
        for (Contract contract : contracts) {
            if (contract != null && tenantId.equals(contract.getTenantId()) && customerId.equals(contract.getCustomerId())) {
                rows.add(contractRow(contract));
            }
        }
        return rows;
    }

    /**
     * 更新合同状态，用于作废、终止等内部经营记录流转。
     */
    public Map<String, Object> updateContractStatus(Long tenantId, Long actorUserId, String roleCode,
                                                    Long contractId, String status) {
        String normalized = normalizeContractStatus(status);
        Contract contract = requireContractMapper().selectOne(new QueryWrapper<Contract>()
                .eq("tenant_id", tenantId)
                .eq("id", contractId));
        if (contract == null || !tenantId.equals(contract.getTenantId())) {
            throw new IllegalArgumentException("合同不存在或不属于当前企业");
        }
        loadWritableCustomer(tenantId, contract.getCustomerId(), actorUserId, roleCode);
        TenantApprovalService approvalService = optionalApprovalService();
        if ("voided".equals(normalized) && approvalService != null) {
            // 合同作废属于高风险动作，先生成审批单，审批通过后再由后续执行入口变更合同状态。
            Map<String, Object> approval = approvalService.submitHighRiskAction(tenantId, actorUserId,
                    "contract_void", contractId, "合同作废审批");
            return row("id", contractId, "tenantId", tenantId, "contractStatus", "pending_void_approval",
                    "approvalRequired", true, "approvalInstanceId", approval.get("id"),
                    "approvalStatus", approval.get("instanceStatus"));
        }
        int updated = requireContractMapper().update(null, new UpdateWrapper<Contract>()
                .set("contract_status", normalized)
                .eq("tenant_id", tenantId)
                .eq("id", contractId));
        if (updated <= 0) {
            throw new IllegalArgumentException("合同不存在或不属于当前企业");
        }
        writeAudit(tenantId, actorUserId, "contract.status_changed", "合同 " + contractId + " 状态更新为 " + normalized);
        return row("id", contractId, "tenantId", tenantId, "contractStatus", normalized);
    }

    /**
     * 执行合同字段必填规则校验，规则服务缺失时不影响旧合同创建路径。
     */
    private void validateFieldRules(Long tenantId, String status, String roleCode, Map<String, Object> body) {
        if (tenantFieldRuleService != null) {
            tenantFieldRuleService.validateRequiredFields(tenantId, "contract", status, null, roleCode, body);
        }
    }

    /**
     * 生成业务对象编号，编号服务未注入时保留旧合同创建必须手输编号的行为。
     */
    private String nextBusinessNumber(Long tenantId, String objectType) {
        if (tenantNumberingRuleService == null) {
            return null;
        }
        return tenantNumberingRuleService.nextNumber(tenantId, objectType, LocalDate.now());
    }

    private Customer loadReadableCustomer(Long tenantId, Long customerId, Long currentUserId, String roleCode) {
        if (customerObjectAccessService != null) {
            return customerObjectAccessService.requireReadableCustomer(tenantId, currentUserId, roleCode, customerId);
        }
        return loadTenantCustomerLegacy(tenantId, customerId, currentUserId, roleCode);
    }

    /**
     * 加载当前用户可写客户，合同状态不能只按合同编号更新。
     */
    private Customer loadWritableCustomer(Long tenantId, Long customerId, Long currentUserId, String roleCode) {
        if (customerObjectAccessService != null) {
            return customerObjectAccessService.requireWritableCustomer(tenantId, currentUserId, roleCode, customerId);
        }
        return loadTenantCustomerLegacy(tenantId, customerId, currentUserId, roleCode);
    }

    /**
     * 兼容轻量单元测试的旧客户加载逻辑。
     */
    private Customer loadTenantCustomerLegacy(Long tenantId, Long customerId, Long currentUserId, String roleCode) {
        QueryWrapper<Customer> query = new QueryWrapper<Customer>().eq("tenant_id", tenantId).eq("id", customerId);
        if ("member".equals(roleCode)) {
            query.eq("owner_user_id", currentUserId);
        }
        Customer customer = requireCustomerMapper().selectOne(query);
        if (customer == null) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        return customer;
    }

    private Quote loadConfirmedQuote(Long tenantId, Long opportunityId, Long quoteId) {
        Quote quote = requireQuoteMapper().selectOne(new QueryWrapper<Quote>()
                .eq("tenant_id", tenantId)
                .eq("id", quoteId)
                .eq("opportunity_id", opportunityId));
        if (quote == null || !"confirmed".equals(quote.getQuoteStatus())) {
            throw new IllegalArgumentException("确认报价不存在或不属于当前商机");
        }
        return quote;
    }

    private Map<String, Object> contractRow(Contract contract) {
        return row("id", contract.getId(), "tenantId", contract.getTenantId(),
                "customerId", contract.getCustomerId(), "opportunityId", contract.getOpportunityId(),
                "quoteId", contract.getQuoteId(), "contractNo", contract.getContractNo(),
                "contractName", contract.getContractName(), "amountCent", contract.getAmountCent(),
                "signedDate", contract.getSignedDate(), "effectiveDate", contract.getEffectiveDate(),
                "expireDate", contract.getExpireDate(), "contractStatus", contract.getContractStatus(),
                "createdByUserId", contract.getCreatedByUserId(), "createdAt", contract.getCreatedAt());
    }

    private String normalizeContractStatus(String status) {
        if (!"active".equals(status) && !"voided".equals(status) && !"expired".equals(status)
                && !"terminated".equals(status) && !"pending_approval".equals(status)
                && !"rejected".equals(status)) {
            throw new IllegalArgumentException("合同状态无效");
        }
        return status;
    }

    private TenantApprovalService optionalApprovalService() {
        return tenantApprovalServiceProvider == null ? null : tenantApprovalServiceProvider.getIfAvailable();
    }

    private Map<String, Object> contractApprovalDecision(Long tenantId, Long amountCent) {
        TenantApprovalRuleService service = tenantApprovalRuleServiceProvider == null
                ? null : tenantApprovalRuleServiceProvider.getIfAvailable();
        if (service == null) {
            return row("approvalRequired", optionalApprovalService() != null, "triggerReason", "approval_rule_missing");
        }
        return service.contractApprovalDecision(tenantId, amountCent);
    }

    private Long optionalLong(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : Long.valueOf(String.valueOf(value).trim());
    }

    private LocalDate optionalDate(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : LocalDate.parse(String.valueOf(value).trim());
    }

    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private String optionalString(Object value, String fallback) {
        return value == null || String.valueOf(value).trim().isEmpty() ? fallback : String.valueOf(value).trim();
    }

    private long safeLong(Integer value) {
        return value == null ? 0L : value.longValue();
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户查询组件不可用");
        }
        return mapper;
    }

    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机查询组件不可用");
        }
        return mapper;
    }

    private QuoteMapper requireQuoteMapper() {
        QuoteMapper mapper = quoteMapperProvider == null ? null : quoteMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("报价单组件不可用");
        }
        return mapper;
    }

    private ContractMapper requireContractMapper() {
        ContractMapper mapper = contractMapperProvider == null ? null : contractMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("合同组件不可用");
        }
        return mapper;
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
