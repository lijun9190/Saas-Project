package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerBusinessRecordMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerBusinessRecord;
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
 * 租户客户业务记录服务，负责客户合同或服务记录新增和查询，并校验关联商机归属。
 */
@Service
public class TenantCustomerBusinessRecordService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<CustomerBusinessRecordMapper> businessRecordMapperProvider;

    /**
     * 注入客户、商机和业务记录 Mapper，所有记录读写都从当前租户客户边界开始。
     */
    @Autowired
    public TenantCustomerBusinessRecordService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                               ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                               ObjectProvider<CustomerBusinessRecordMapper> businessRecordMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.businessRecordMapperProvider = businessRecordMapperProvider;
    }

    /**
     * 新增客户业务记录，关联商机可选但必须属于当前租户当前客户。
     */
    public Map<String, Object> createBusinessRecord(Long tenantId, Long actorUserId, String roleCode,
                                                    Long customerId, Map<String, Object> body) {
        loadTenantCustomerForRead(tenantId, customerId, actorUserId, roleCode);
        Long opportunityId = optionalLong(body.get("opportunityId"));
        if (opportunityId != null) {
            ensureTenantCustomerOpportunity(tenantId, customerId, opportunityId);
        }
        CustomerBusinessRecord record = new CustomerBusinessRecord(null, tenantId, customerId, opportunityId,
                stringValue(body.get("recordName"), "业务记录名称不能为空"),
                nonNegativeLong(body.get("amountCent"), "金额不能小于 0"),
                normalizeStatus(body.get("recordStatus")),
                optionalDate(body.get("startDate")),
                optionalDate(body.get("endDate")),
                actorUserId);
        requireBusinessRecordMapper().insert(record);
        return businessRecordRow(record);
    }

    /**
     * 查询当前租户当前客户业务记录，普通成员只能读取本人负责客户的记录。
     */
    public List<Map<String, Object>> businessRecords(Long tenantId, Long currentUserId,
                                                     String roleCode, Long customerId) {
        loadTenantCustomerForRead(tenantId, customerId, currentUserId, roleCode);
        List<CustomerBusinessRecord> records = requireBusinessRecordMapper()
                .selectList(tenantScope(tenantId).customerBusinessRecordQuery(customerId).orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (records == null) {
            return rows;
        }
        for (CustomerBusinessRecord record : records) {
            if (record != null && tenantId.equals(record.getTenantId()) && customerId.equals(record.getCustomerId())) {
                rows.add(businessRecordRow(record));
            }
        }
        return rows;
    }

    /**
     * 按当前租户和角色范围读取客户，避免业务记录挂载到无权客户。
     */
    private Customer loadTenantCustomerForRead(Long tenantId, Long customerId, Long currentUserId, String roleCode) {
        Long ownerScope = canReadAllCrm(roleCode) ? null : currentUserId;
        QueryWrapper<Customer> query = tenantScope(tenantId).customerQuery().eq("id", customerId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        Customer customer = requireCustomerMapper().selectOne(query);
        if (customer == null) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        return customer;
    }

    /**
     * 校验关联商机必须属于当前租户当前客户，避免业务记录跨客户挂载。
     */
    private void ensureTenantCustomerOpportunity(Long tenantId, Long customerId, Long opportunityId) {
        Opportunity opportunity = requireOpportunityMapper().selectOne(tenantScope(tenantId)
                .opportunityQuery()
                .eq("id", opportunityId)
                .eq("customer_id", customerId));
        if (opportunity == null) {
            throw new IllegalArgumentException("关联商机不存在或不属于当前客户");
        }
    }

    /**
     * 将业务记录模型转换为前端客户详情展示字段。
     */
    private Map<String, Object> businessRecordRow(CustomerBusinessRecord record) {
        return row("id", record.getId(), "tenantId", record.getTenantId(),
                "customerId", record.getCustomerId(), "opportunityId", record.getOpportunityId(),
                "recordName", record.getRecordName(), "amountCent", record.getAmountCent(),
                "recordStatus", record.getRecordStatus(), "startDate", record.getStartDate(),
                "endDate", record.getEndDate(), "createdByUserId", record.getCreatedByUserId(),
                "createdAt", record.getCreatedAt());
    }

    /**
     * 判断当前角色是否可读取租户内全部 CRM 客户。
     */
    private boolean canReadAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode)
                || "admin".equals(roleCode) || "tenant_admin".equals(roleCode);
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

    private CustomerBusinessRecordMapper requireBusinessRecordMapper() {
        CustomerBusinessRecordMapper mapper = businessRecordMapperProvider == null
                ? null : businessRecordMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户业务记录组件不可用");
        }
        return mapper;
    }

    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private String normalizeStatus(Object value) {
        String status = stringValue(value, "业务状态不能为空");
        if (!"draft".equals(status) && !"active".equals(status) && !"expired".equals(status)
                && !"terminated".equals(status)) {
            throw new IllegalArgumentException("业务状态无效");
        }
        return status;
    }

    private Long optionalLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return Long.valueOf(String.valueOf(value).trim());
    }

    private Long nonNegativeLong(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return 0L;
        }
        long parsed = Long.parseLong(String.valueOf(value).trim());
        if (parsed < 0) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    private LocalDate optionalDate(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return LocalDate.parse(String.valueOf(value).trim());
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
