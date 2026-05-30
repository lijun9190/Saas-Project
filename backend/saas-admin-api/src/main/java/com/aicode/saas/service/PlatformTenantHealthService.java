package com.aicode.saas.service;

import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.auth.model.LoginLog;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台租户健康度服务，汇总租户活跃、登录和 CRM 使用量等非敏感运营指标。
 */
@Service
public class PlatformTenantHealthService {
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<LoginLogMapper> loginLogMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;

    /**
     * 注入健康度依赖，输出仅包含租户 ID、状态和汇总数量，不返回联系人等敏感信息。
     */
    @Autowired
    public PlatformTenantHealthService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                       ObjectProvider<LoginLogMapper> loginLogMapperProvider,
                                       ObjectProvider<LeadMapper> leadMapperProvider,
                                       ObjectProvider<CustomerMapper> customerMapperProvider) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.loginLogMapperProvider = loginLogMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
    }

    /**
     * 查询平台租户健康度列表，按汇总数量识别低活跃和高风险租户。
     */
    public List<Map<String, Object>> tenantHealthRows() {
        List<Tenant> tenants = requireTenantMapper().selectList(new QueryWrapper<Tenant>());
        List<Map<String, Object>> rows = new ArrayList<>();
        if (tenants != null) {
            for (Tenant tenant : tenants) {
                Long tenantId = tenant.getId();
                long loginCount = countLogins(tenantId);
                long leadCount = countLeads(tenantId);
                long customerCount = countCustomers(tenantId);
                rows.add(row("tenantId", tenantId, "status", tenant.getStatus(),
                        "loginCount", loginCount, "crmUsageCount", leadCount + customerCount,
                        "riskLevel", riskLevel(loginCount, leadCount + customerCount)));
            }
        }
        return rows;
    }

    private String riskLevel(long loginCount, long crmUsageCount) {
        if (loginCount == 0 || crmUsageCount == 0) {
            return "high";
        }
        if (loginCount < 3 || crmUsageCount < 5) {
            return "medium";
        }
        return "low";
    }

    private long countLogins(Long tenantId) {
        LoginLogMapper mapper = loginLogMapperProvider == null ? null : loginLogMapperProvider.getIfAvailable();
        Long count = mapper == null ? 0L : mapper.selectCount(new QueryWrapper<LoginLog>().eq("tenant_id", tenantId));
        return count == null ? 0L : count;
    }

    private long countLeads(Long tenantId) {
        LeadMapper mapper = leadMapperProvider == null ? null : leadMapperProvider.getIfAvailable();
        Long count = mapper == null ? 0L : mapper.selectCount(new QueryWrapper<Lead>().eq("tenant_id", tenantId));
        return count == null ? 0L : count;
    }

    private long countCustomers(Long tenantId) {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        Long count = mapper == null ? 0L : mapper.selectCount(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
        return count == null ? 0L : count;
    }

    private TenantMapper requireTenantMapper() {
        TenantMapper mapper = tenantMapperProvider == null ? null : tenantMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户组件不可用");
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
