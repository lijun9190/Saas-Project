package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户拜访路线服务，负责在不接地图服务前提下生成附近客户和今日路线清单。
 */
@Service
public class TenantVisitRouteService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<VisitPlanMapper> visitPlanMapperProvider;

    /**
     * 注入路线服务依赖，客户和拜访计划都按当前租户范围读取。
     */
    @Autowired
    public TenantVisitRouteService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                   ObjectProvider<VisitPlanMapper> visitPlanMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.visitPlanMapperProvider = visitPlanMapperProvider;
    }

    /**
     * 查询今日路线卡片，地区筛选只做文本匹配，不依赖外部地图服务。
     */
    public List<Map<String, Object>> todayRoutes(Long tenantId, Long currentUserId, String roleCode,
                                                 String regionKeyword, LocalDateTime now) {
        List<Customer> customers = requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
        List<VisitPlan> plans = requireVisitPlanMapper().selectList(new QueryWrapper<VisitPlan>()
                .eq("tenant_id", tenantId)
                .ge("planned_at", now.toLocalDate().atStartOfDay())
                .lt("planned_at", now.toLocalDate().plusDays(1).atStartOfDay()));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (VisitPlan plan : plans) {
            if (plan == null || !tenantId.equals(plan.getTenantId()) || ("member".equals(roleCode) && !currentUserId.equals(plan.getOwnerUserId()))) {
                continue;
            }
            Customer customer = findCustomer(customers, tenantId, plan.getCustomerId());
            if (customer == null || !matchesRegion(customer, regionKeyword)) {
                continue;
            }
            rows.add(row("visitPlanId", plan.getId(), "customerId", customer.getId(), "customerName", customer.getName(),
                    "plannedAt", plan.getPlannedAt(), "purpose", plan.getPurpose(), "address", customer.getAddress(),
                    "longitude", customer.getLongitude(), "latitude", customer.getLatitude()));
        }
        return rows;
    }

    private Customer findCustomer(List<Customer> customers, Long tenantId, Long customerId) {
        for (Customer customer : customers) {
            if (customer != null && tenantId.equals(customer.getTenantId()) && customerId.equals(customer.getId())) {
                return customer;
            }
        }
        return null;
    }

    private boolean matchesRegion(Customer customer, String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return true;
        }
        String text = (customer.getRegion() == null ? "" : customer.getRegion()) + " " + (customer.getAddress() == null ? "" : customer.getAddress());
        return text.contains(keyword.trim());
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    private VisitPlanMapper requireVisitPlanMapper() {
        VisitPlanMapper mapper = visitPlanMapperProvider == null ? null : visitPlanMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("拜访计划组件不可用");
        }
        return mapper;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
