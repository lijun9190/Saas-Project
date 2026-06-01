package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.integration.mapper.ApiKeyMapper;
import com.aicode.saas.module.integration.mapper.ApiUsageLogMapper;
import com.aicode.saas.module.integration.model.ApiKey;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 开放 CRM API 服务，负责 API Key 鉴权、scope 校验和轻量开放读写接口。
 */
@Service
public class OpenCrmApiService {
    private final ObjectProvider<ApiKeyMapper> apiKeyMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<ApiUsageLogMapper> apiUsageLogMapperProvider;

    /**
     * 注入开放 API 依赖，所有数据读写都从 API Key 所属租户推导边界。
     */
    @Autowired
    public OpenCrmApiService(ObjectProvider<ApiKeyMapper> apiKeyMapperProvider,
                             ObjectProvider<CustomerMapper> customerMapperProvider,
                             ObjectProvider<LeadMapper> leadMapperProvider,
                             ObjectProvider<ApiUsageLogMapper> apiUsageLogMapperProvider) {
        this.apiKeyMapperProvider = apiKeyMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.apiUsageLogMapperProvider = apiUsageLogMapperProvider;
    }

    /**
     * 开放查询接口，按对象和 read scope 返回脱敏字段。
     */
    public List<Map<String, Object>> query(String plainKey, String objectType, Map<String, Object> params) {
        ApiKey key = authenticate(plainKey);
        requireScope(key, objectType + ":read");
        if ("customer".equals(objectType)) {
            List<Map<String, Object>> rows = new ArrayList<>();
            for (Customer customer : requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", key.getTenantId()))) {
                if (customer != null && key.getTenantId().equals(customer.getTenantId())) {
                    rows.add(row("id", customer.getId(), "tenantId", customer.getTenantId(), "name", customer.getName(),
                            "contactName", customer.getContactName(), "ownerUserId", customer.getOwnerUserId()));
                }
            }
            return rows;
        }
        return Collections.emptyList();
    }

    /**
     * 开放写入接口，写入租户来自 API Key，不能由请求体覆盖。
     */
    public Map<String, Object> create(String plainKey, String objectType, Map<String, Object> body) {
        ApiKey key = authenticate(plainKey);
        requireScope(key, objectType + ":write");
        if ("lead".equals(objectType)) {
            Lead lead = new Lead(null, key.getTenantId(), required(body.get("name"), "线索名称不能为空"),
                    required(body.get("source"), "线索来源不能为空"), key.getCreatedByUserId());
            LeadMapper mapper = leadMapperProvider == null ? null : leadMapperProvider.getIfAvailable();
            if (mapper != null) {
                mapper.insert(lead);
            }
            return row("id", lead.getId(), "tenantId", lead.getTenantId(), "name", lead.getName(), "source", lead.getSource());
        }
        throw new IllegalArgumentException("开放写入对象不支持");
    }

    /**
     * 复用 API Key 服务的哈希算法，测试和控制器可用同一口径。
     */
    public static String hashKey(String plainKey) {
        return TenantApiKeyService.hashKey(plainKey);
    }

    private ApiKey authenticate(String plainKey) {
        String hash = hashKey(plainKey);
        List<ApiKey> keys = requireApiKeyMapper().selectList(new QueryWrapper<ApiKey>().eq("key_hash", hash).eq("key_status", "active"));
        for (ApiKey key : keys) {
            if (key != null && hash.equals(key.getKeyHash()) && "active".equals(key.getKeyStatus())) {
                return key;
            }
        }
        throw new IllegalArgumentException("API Key 无效");
    }

    private void requireScope(ApiKey key, String scope) {
        String scopeConfig = key.getScopeConfig() == null ? "" : key.getScopeConfig();
        if (!scopeConfig.contains(scope) && !scopeConfig.contains("*")) {
            throw new IllegalStateException("API Key 权限不足");
        }
    }

    private ApiKeyMapper requireApiKeyMapper() {
        ApiKeyMapper mapper = apiKeyMapperProvider == null ? null : apiKeyMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("API Key 组件不可用");
        }
        return mapper;
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    private String required(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
