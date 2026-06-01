package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerSuccessVisitMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerSuccessVisit;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户客户成功看板服务，聚合续约风险、逾期工单、低满意度和待回访客户。
 */
@Service
public class TenantCustomerSuccessDashboardService {
    private static final int LOW_SATISFACTION_SCORE = 3;
    private static final int EXPIRING_CONTRACT_DAYS = 30;
    private static final int PENDING_VISIT_DAYS = 30;

    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<CustomerSuccessVisitMapper> visitMapperProvider;
    private final ObjectProvider<TenantTicketSlaService> ticketSlaServiceProvider;
    private TenantAutomationExecutionService automationExecutionService;

    /**
     * 注入客户成功看板读模型依赖，所有指标都在当前租户和可见负责人范围内聚合。
     */
    @Autowired
    public TenantCustomerSuccessDashboardService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                                 ObjectProvider<ContractMapper> contractMapperProvider,
                                                 ObjectProvider<CustomerSuccessVisitMapper> visitMapperProvider,
                                                 ObjectProvider<TenantTicketSlaService> ticketSlaServiceProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.contractMapperProvider = contractMapperProvider;
        this.visitMapperProvider = visitMapperProvider;
        this.ticketSlaServiceProvider = ticketSlaServiceProvider;
    }

    /**
     * 注入自动化执行器，客户成功风险只触发站内动作并复用自动化重复保护。
     */
    @Autowired(required = false)
    public void setAutomationExecutionService(TenantAutomationExecutionService automationExecutionService) {
        this.automationExecutionService = automationExecutionService;
    }

    /**
     * 查询客户成功看板，支持按负责人、生命周期和健康状态收敛指标。
     */
    public Map<String, Object> dashboard(Long tenantId, Long currentUserId, String roleCode, Map<String, Object> filters) {
        Long ownerScope = ownerScope(currentUserId, roleCode, optionalLong(filters.get("ownerUserId")));
        String lifecycleStage = optionalString(filters.get("lifecycleStage"));
        String healthStatus = optionalString(filters.get("healthStatus"));
        List<Customer> customers = currentCustomers(tenantId, ownerScope, lifecycleStage, healthStatus);
        List<Contract> contracts = currentContracts(tenantId, customers);
        List<CustomerSuccessVisit> visits = currentVisits(tenantId, customers);
        List<Map<String, Object>> pendingVisitCustomers = pendingVisitCustomers(customers, visits);
        triggerCustomerSuccessAutomation(tenantId, currentUserId, customers, visits);
        return row("renewalRiskCustomers", renewalRiskCustomers(customers, contracts),
                "overdueTickets", ticketRisks(tenantId, currentUserId, roleCode),
                "lowSatisfactionCustomers", lowSatisfactionCustomers(customers, visits),
                "expiringContracts", expiringContracts(contracts),
                "pendingVisitCustomers", pendingVisitCustomers);
    }

    /**
     * 对待回访客户触发客户沉睡自动化，facts 只包含负责人、生命周期、健康状态和未回访天数。
     */
    private void triggerCustomerSuccessAutomation(Long tenantId, Long currentUserId, List<Customer> customers,
                                                  List<CustomerSuccessVisit> visits) {
        if (automationExecutionService == null) {
            return;
        }
        for (Customer customer : customers) {
            CustomerSuccessVisit latest = latestVisit(customer.getId(), visits);
            Long unfollowedDays = latest == null || latest.getVisitedAt() == null
                    ? PENDING_VISIT_DAYS : ChronoUnit.DAYS.between(latest.getVisitedAt().toLocalDate(), LocalDate.now());
            if (unfollowedDays >= PENDING_VISIT_DAYS) {
                automationExecutionService.executeObjectTriggeredRules(tenantId, currentUserId,
                        "customer_stale", "customer", customer.getId(), row(
                                "ownerUserId", customer.getOwnerUserId(),
                                "lifecycle", customer.getLifecycleStage(),
                                "priority", customer.getPriority(),
                                "unfollowedDays", unfollowedDays
                        ));
            }
        }
    }

    private List<Customer> currentCustomers(Long tenantId, Long ownerScope, String lifecycleStage, String healthStatus) {
        QueryWrapper<Customer> query = new QueryWrapper<Customer>().eq("tenant_id", tenantId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        if (lifecycleStage != null) {
            query.eq("lifecycle_stage", lifecycleStage);
        }
        if (healthStatus != null) {
            query.eq("health_status", healthStatus);
        }
        List<Customer> rows = requireCustomerMapper().selectList(query);
        List<Customer> customers = new ArrayList<>();
        if (rows == null) {
            return customers;
        }
        for (Customer customer : rows) {
            if (customer != null && tenantId.equals(customer.getTenantId())
                    && (ownerScope == null || ownerScope.equals(customer.getOwnerUserId()))
                    && matches(lifecycleStage, customer.getLifecycleStage())
                    && matches(healthStatus, customer.getHealthStatus())) {
                customers.add(customer);
            }
        }
        return customers;
    }

    private List<Contract> currentContracts(Long tenantId, List<Customer> customers) {
        ContractMapper mapper = contractMapper();
        List<Contract> contracts = new ArrayList<>();
        if (mapper == null || customers.isEmpty()) {
            return contracts;
        }
        List<Contract> rows = mapper.selectList(new QueryWrapper<Contract>().eq("tenant_id", tenantId));
        if (rows == null) {
            return contracts;
        }
        for (Contract contract : rows) {
            if (contract != null && tenantId.equals(contract.getTenantId())
                    && containsCustomer(customers, contract.getCustomerId())) {
                contracts.add(contract);
            }
        }
        return contracts;
    }

    private List<CustomerSuccessVisit> currentVisits(Long tenantId, List<Customer> customers) {
        CustomerSuccessVisitMapper mapper = visitMapper();
        List<CustomerSuccessVisit> visits = new ArrayList<>();
        if (mapper == null || customers.isEmpty()) {
            return visits;
        }
        List<CustomerSuccessVisit> rows = mapper.selectList(new QueryWrapper<CustomerSuccessVisit>().eq("tenant_id", tenantId));
        if (rows == null) {
            return visits;
        }
        for (CustomerSuccessVisit visit : rows) {
            if (visit != null && tenantId.equals(visit.getTenantId())
                    && containsCustomer(customers, visit.getCustomerId())) {
                visits.add(visit);
            }
        }
        return visits;
    }

    private List<Map<String, Object>> renewalRiskCustomers(List<Customer> customers, List<Contract> contracts) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Customer customer : customers) {
            if ("risk".equals(customer.getHealthStatus()) || hasExpiringContract(customer.getId(), contracts)) {
                rows.add(customerRow(customer));
            }
        }
        return rows;
    }

    private List<Map<String, Object>> lowSatisfactionCustomers(List<Customer> customers, List<CustomerSuccessVisit> visits) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Customer customer : customers) {
            CustomerSuccessVisit latest = latestVisit(customer.getId(), visits);
            if (latest != null && latest.getSatisfactionScore() != null
                    && latest.getSatisfactionScore() <= LOW_SATISFACTION_SCORE) {
                Map<String, Object> row = customerRow(customer);
                row.put("latestSatisfactionScore", latest.getSatisfactionScore());
                rows.add(row);
            }
        }
        return rows;
    }

    private List<Map<String, Object>> expiringContracts(List<Contract> contracts) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Contract contract : contracts) {
            if (isExpiring(contract)) {
                rows.add(row("contractId", contract.getId(), "customerId", contract.getCustomerId(),
                        "contractName", contract.getContractName(), "expireDate", contract.getExpireDate()));
            }
        }
        return rows;
    }

    private List<Map<String, Object>> pendingVisitCustomers(List<Customer> customers, List<CustomerSuccessVisit> visits) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Customer customer : customers) {
            CustomerSuccessVisit latest = latestVisit(customer.getId(), visits);
            if (latest == null || latest.getVisitedAt() == null
                    || ChronoUnit.DAYS.between(latest.getVisitedAt().toLocalDate(), LocalDate.now()) >= PENDING_VISIT_DAYS) {
                rows.add(customerRow(customer));
            }
        }
        return rows;
    }

    private List<Map<String, Object>> ticketRisks(Long tenantId, Long currentUserId, String roleCode) {
        TenantTicketSlaService service = ticketSlaServiceProvider == null ? null : ticketSlaServiceProvider.getIfAvailable();
        return service == null ? new ArrayList<Map<String, Object>>() : service.ticketRiskRows(tenantId, currentUserId, roleCode);
    }

    private boolean hasExpiringContract(Long customerId, List<Contract> contracts) {
        for (Contract contract : contracts) {
            if (customerId.equals(contract.getCustomerId()) && isExpiring(contract)) {
                return true;
            }
        }
        return false;
    }

    private boolean isExpiring(Contract contract) {
        return contract.getExpireDate() != null
                && !contract.getExpireDate().isBefore(LocalDate.now())
                && !contract.getExpireDate().isAfter(LocalDate.now().plusDays(EXPIRING_CONTRACT_DAYS));
    }

    private CustomerSuccessVisit latestVisit(Long customerId, List<CustomerSuccessVisit> visits) {
        CustomerSuccessVisit latest = null;
        for (CustomerSuccessVisit visit : visits) {
            if (customerId.equals(visit.getCustomerId())
                    && (latest == null || (visit.getVisitedAt() != null && visit.getVisitedAt().isAfter(latest.getVisitedAt())))) {
                latest = visit;
            }
        }
        return latest;
    }

    private boolean containsCustomer(List<Customer> customers, Long customerId) {
        for (Customer customer : customers) {
            if (customerId != null && customerId.equals(customer.getId())) {
                return true;
            }
        }
        return false;
    }

    private Map<String, Object> customerRow(Customer customer) {
        return row("customerId", customer.getId(), "customerName", customer.getName(),
                "ownerUserId", customer.getOwnerUserId(), "lifecycleStage", customer.getLifecycleStage(),
                "healthStatus", customer.getHealthStatus());
    }

    private Long ownerScope(Long currentUserId, String roleCode, Long requestedOwnerUserId) {
        return "member".equals(roleCode) ? currentUserId : requestedOwnerUserId;
    }

    private boolean matches(String expected, String actual) {
        return expected == null || expected.equals(actual);
    }

    private Long optionalLong(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : Long.valueOf(String.valueOf(value).trim());
    }

    private String optionalString(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : String.valueOf(value).trim();
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    private ContractMapper contractMapper() {
        return contractMapperProvider == null ? null : contractMapperProvider.getIfAvailable();
    }

    private CustomerSuccessVisitMapper visitMapper() {
        return visitMapperProvider == null ? null : visitMapperProvider.getIfAvailable();
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
