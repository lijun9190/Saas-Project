package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerSuccessVisitMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerSuccessVisit;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.Ticket;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 租户集团客户汇总服务，负责按母子客户层级汇总商机、合同、工单、回访和续约风险。
 */
@Service
public class TenantCustomerGroupReportService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<TicketMapper> ticketMapperProvider;
    private final ObjectProvider<CustomerSuccessVisitMapper> visitMapperProvider;

    /**
     * 注入集团汇总依赖，所有聚合数据源都必须在当前租户客户集合内过滤。
     */
    @Autowired
    public TenantCustomerGroupReportService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                            ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                            ObjectProvider<ContractMapper> contractMapperProvider,
                                            ObjectProvider<TicketMapper> ticketMapperProvider,
                                            ObjectProvider<CustomerSuccessVisitMapper> visitMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.contractMapperProvider = contractMapperProvider;
        this.ticketMapperProvider = ticketMapperProvider;
        this.visitMapperProvider = visitMapperProvider;
    }

    /**
     * 汇总集团客户经营指标，普通成员入口沿用客户负责人范围防止越权读取下属客户。
     */
    public Map<String, Object> groupSummary(Long tenantId, Long customerId, Long currentUserId, String roleCode) {
        Customer root = loadReadableCustomer(tenantId, customerId, currentUserId, roleCode);
        Long groupRootId = root.getParentCustomerId() == null ? root.getId() : root.getParentCustomerId();
        List<Customer> allCustomers = requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
        List<Customer> groupCustomers = new ArrayList<>();
        Set<Long> groupCustomerIds = new HashSet<>();
        for (Customer customer : allCustomers) {
            if (customer == null || !tenantId.equals(customer.getTenantId())) {
                continue;
            }
            if (groupRootId.equals(customer.getId()) || groupRootId.equals(customer.getParentCustomerId())
                    || customerId.equals(customer.getId())) {
                groupCustomers.add(customer);
                groupCustomerIds.add(customer.getId());
            }
        }
        return row("groupCustomerId", groupRootId, "customerCount", groupCustomers.size(),
                "customers", customerRows(groupCustomers),
                "opportunityAmountCent", opportunityAmount(tenantId, groupCustomerIds, false),
                "wonOpportunityAmountCent", opportunityAmount(tenantId, groupCustomerIds, true),
                "contractAmountCent", contractAmount(tenantId, groupCustomerIds),
                "openTicketCount", openTicketCount(tenantId, groupCustomerIds),
                "successVisitCount", visitCount(tenantId, groupCustomerIds),
                "renewalRiskCount", renewalRiskCount(tenantId, groupCustomerIds));
    }

    private Customer loadReadableCustomer(Long tenantId, Long customerId, Long currentUserId, String roleCode) {
        QueryWrapper<Customer> query = new QueryWrapper<Customer>().eq("tenant_id", tenantId).eq("id", customerId);
        if ("member".equals(roleCode)) {
            query.eq("owner_user_id", currentUserId);
        }
        Customer customer = requireCustomerMapper().selectOne(query);
        if (customer == null || !tenantId.equals(customer.getTenantId())) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        return customer;
    }

    private long opportunityAmount(Long tenantId, Set<Long> customerIds, boolean wonOnly) {
        OpportunityMapper mapper = optionalMapper(opportunityMapperProvider);
        if (mapper == null || customerIds.isEmpty()) {
            return 0L;
        }
        long amount = 0L;
        for (Opportunity opportunity : mapper.selectList(new QueryWrapper<Opportunity>().eq("tenant_id", tenantId))) {
            if (opportunity == null || !tenantId.equals(opportunity.getTenantId())
                    || !customerIds.contains(opportunity.getCustomerId())) {
                continue;
            }
            if (wonOnly && !"won".equals(opportunity.getStatus())) {
                continue;
            }
            amount += opportunity.getAmountCent() == null ? 0 : opportunity.getAmountCent();
        }
        return amount;
    }

    private long contractAmount(Long tenantId, Set<Long> customerIds) {
        ContractMapper mapper = optionalMapper(contractMapperProvider);
        if (mapper == null || customerIds.isEmpty()) {
            return 0L;
        }
        long amount = 0L;
        for (Contract contract : mapper.selectList(new QueryWrapper<Contract>().eq("tenant_id", tenantId))) {
            if (contract != null && tenantId.equals(contract.getTenantId()) && customerIds.contains(contract.getCustomerId())) {
                amount += contract.getAmountCent() == null ? 0 : contract.getAmountCent();
            }
        }
        return amount;
    }

    private int openTicketCount(Long tenantId, Set<Long> customerIds) {
        TicketMapper mapper = optionalMapper(ticketMapperProvider);
        if (mapper == null || customerIds.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (Ticket ticket : mapper.selectList(new QueryWrapper<Ticket>().eq("tenant_id", tenantId))) {
            if (ticket != null && tenantId.equals(ticket.getTenantId()) && customerIds.contains(ticket.getCustomerId())
                    && !"closed".equals(ticket.getTicketStatus()) && !"resolved".equals(ticket.getTicketStatus())) {
                count++;
            }
        }
        return count;
    }

    private int visitCount(Long tenantId, Set<Long> customerIds) {
        CustomerSuccessVisitMapper mapper = optionalMapper(visitMapperProvider);
        if (mapper == null || customerIds.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (CustomerSuccessVisit visit : mapper.selectList(new QueryWrapper<CustomerSuccessVisit>().eq("tenant_id", tenantId))) {
            if (visit != null && tenantId.equals(visit.getTenantId()) && customerIds.contains(visit.getCustomerId())) {
                count++;
            }
        }
        return count;
    }

    private int renewalRiskCount(Long tenantId, Set<Long> customerIds) {
        ContractMapper mapper = optionalMapper(contractMapperProvider);
        if (mapper == null || customerIds.isEmpty()) {
            return 0;
        }
        LocalDate riskLine = LocalDate.now().plusDays(30);
        int count = 0;
        for (Contract contract : mapper.selectList(new QueryWrapper<Contract>().eq("tenant_id", tenantId))) {
            if (contract != null && tenantId.equals(contract.getTenantId()) && customerIds.contains(contract.getCustomerId())
                    && "active".equals(contract.getContractStatus()) && contract.getExpireDate() != null
                    && !contract.getExpireDate().isAfter(riskLine)) {
                count++;
            }
        }
        return count;
    }

    private List<Map<String, Object>> customerRows(List<Customer> customers) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Customer customer : customers) {
            rows.add(row("id", customer.getId(), "name", customer.getName(),
                    "parentCustomerId", customer.getParentCustomerId(), "ownerUserId", customer.getOwnerUserId()));
        }
        return rows;
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = optionalMapper(customerMapperProvider);
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    private <T> T optionalMapper(ObjectProvider<T> provider) {
        return provider == null ? null : provider.getIfAvailable();
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
