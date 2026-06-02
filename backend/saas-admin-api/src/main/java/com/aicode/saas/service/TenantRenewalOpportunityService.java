package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Opportunity;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 续约商机建议服务，负责从临期合同生成可确认建议并按来源合同保持幂等。
 */
@Service
public class TenantRenewalOpportunityService {
    private static final int DEFAULT_RENEWAL_DAYS = 30;
    private static final String SUGGESTION_REASON = "临期合同缺少续约商机";

    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;

    /**
     * 注入合同和商机 Mapper，续约建议只读取当前租户内的有效合同和未关闭商机。
     */
    @Autowired
    public TenantRenewalOpportunityService(ObjectProvider<ContractMapper> contractMapperProvider,
                                           ObjectProvider<OpportunityMapper> opportunityMapperProvider) {
        this.contractMapperProvider = contractMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
    }

    /**
     * 查询续约商机建议，普通成员只能看到自己可处理的合同来源。
     */
    public List<Map<String, Object>> renewalOpportunitySuggestions(Long tenantId, Long currentUserId,
                                                                   String roleCode, Map<String, Object> filters) {
        Long ownerScope = "member".equals(roleCode) ? currentUserId : optionalLong(filters, "ownerUserId");
        List<Contract> contracts = requireContractMapper().selectList(new QueryWrapper<Contract>()
                .eq("tenant_id", tenantId)
                .eq("contract_status", "active"));
        List<Map<String, Object>> suggestions = new ArrayList<>();
        for (Contract contract : safeList(contracts)) {
            if (!isCurrentExpiringContract(contract, tenantId) || renewalOpportunityExists(tenantId, contract.getId())) {
                continue;
            }
            if (ownerScope != null && !ownerScope.equals(contract.getCreatedByUserId())) {
                continue;
            }
            suggestions.add(row("sourceContractId", contract.getId(),
                    "sourceCustomerId", contract.getCustomerId(),
                    "contractName", contract.getContractName(),
                    "amountCent", contract.getAmountCent(),
                    "expireDate", contract.getExpireDate(),
                    "suggestionReason", SUGGESTION_REASON));
        }
        return suggestions;
    }

    /**
     * 确认创建续约商机，重复确认同一来源合同直接返回已有商机编号。
     */
    public Map<String, Object> createSuggestedRenewalOpportunity(Long tenantId, Long actorUserId, Long contractId) {
        Opportunity existing = existingSourceOpportunity(tenantId, contractId);
        if (existing != null) {
            return row("duplicated", true, "opportunityId", existing.getId(),
                    "sourceContractId", contractId, "sourceCustomerId", existing.getSourceCustomerId());
        }
        Contract contract = requireContractMapper().selectOne(new QueryWrapper<Contract>()
                .eq("tenant_id", tenantId)
                .eq("id", contractId)
                .eq("contract_status", "active"));
        if (!isCurrentExpiringContract(contract, tenantId)) {
            throw new IllegalArgumentException("合同不存在、已失效或不在续约建议窗口内");
        }
        Opportunity opportunity = new Opportunity(null, tenantId, contract.getCustomerId(),
                contract.getContractName() + "续约商机", actorUserId,
                contract.getAmountCent() == null ? 0 : contract.getAmountCent().intValue(),
                "renewal_check", contract.getExpireDate() == null ? null : contract.getExpireDate().plusDays(30), null);
        opportunity.markRenewalSource(contract.getId(), contract.getCustomerId(), SUGGESTION_REASON);
        requireOpportunityMapper().insert(opportunity);
        return row("duplicated", false, "opportunityId", opportunity.getId(),
                "sourceContractId", contract.getId(), "sourceCustomerId", contract.getCustomerId(),
                "suggestionReason", SUGGESTION_REASON);
    }

    private boolean renewalOpportunityExists(Long tenantId, Long contractId) {
        List<Opportunity> rows = requireOpportunityMapper().selectList(new QueryWrapper<Opportunity>()
                .eq("tenant_id", tenantId)
                .eq("source_contract_id", contractId)
                .ne("status", "lost"));
        return rows != null && !rows.isEmpty();
    }

    private Opportunity existingSourceOpportunity(Long tenantId, Long contractId) {
        return requireOpportunityMapper().selectOne(new QueryWrapper<Opportunity>()
                .eq("tenant_id", tenantId)
                .eq("source_contract_id", contractId)
                .ne("status", "lost"));
    }

    private boolean isCurrentExpiringContract(Contract contract, Long tenantId) {
        LocalDate today = LocalDate.now();
        return contract != null && tenantId.equals(contract.getTenantId())
                && "active".equals(contract.getContractStatus())
                && contract.getExpireDate() != null
                && !contract.getExpireDate().isBefore(today)
                && !contract.getExpireDate().isAfter(today.plusDays(DEFAULT_RENEWAL_DAYS));
    }

    private Long optionalLong(Map<String, Object> filters, String key) {
        if (filters == null || filters.get(key) == null || String.valueOf(filters.get(key)).trim().isEmpty()) {
            return null;
        }
        return Long.valueOf(String.valueOf(filters.get(key)).trim());
    }

    private ContractMapper requireContractMapper() {
        ContractMapper mapper = contractMapperProvider == null ? null : contractMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("合同组件不可用");
        }
        return mapper;
    }

    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机组件不可用");
        }
        return mapper;
    }

    private <T> List<T> safeList(List<T> rows) {
        return rows == null ? new ArrayList<T>() : rows;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
