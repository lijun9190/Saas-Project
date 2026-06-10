package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerLifecycleHistoryMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerLifecycleHistory;
import com.aicode.saas.module.crm.model.FollowTask;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 续约 playbook 服务，负责客户成功阶段推进和续约动作清单批量待办。
 */
@Service
public class TenantRenewalPlaybookService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<CustomerLifecycleHistoryMapper> lifecycleHistoryMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入 playbook 依赖，所有待办和阶段变更都绑定当前租户。
     */
    @Autowired
    public TenantRenewalPlaybookService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                        ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                        ObjectProvider<CustomerLifecycleHistoryMapper> lifecycleHistoryMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.lifecycleHistoryMapperProvider = lifecycleHistoryMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 为风险客户批量创建续约 playbook 待办，普通成员只能处理本人客户。
     */
    public Map<String, Object> createPlaybookTasks(Long tenantId, Long actorUserId, String roleCode,
                                                   Map<String, Object> filters) {
        Long ownerScope = "member".equals(roleCode) ? actorUserId : optionalLong(filters, "ownerUserId");
        List<Map<String, Object>> checklist = actionChecklist();
        int created = 0;
        for (Customer customer : safeList(requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId)))) {
            if (!isTargetCustomer(customer, tenantId, ownerScope)) {
                continue;
            }
            for (Map<String, Object> action : checklist) {
                requireFollowTaskMapper().insert(new FollowTask(null, tenantId, customer.getOwnerUserId(),
                        "customer", customer.getId(), String.valueOf(action.get("label")),
                        String.valueOf(action.get("description")), LocalDateTime.now().plusDays(longValue(action.get("dueDays")))));
            }
            created++;
        }
        return row("createdTaskCount", created, "actionChecklist", checklist);
    }

    /**
     * 推进客户成功阶段，并将阶段变化写入客户时间线和审计记录。
     */
    public Map<String, Object> advanceSuccessStage(Long tenantId, Long actorUserId, String roleCode, Long customerId,
                                                   String nextStage, String reason) {
        String stage = requiredString(nextStage, "客户成功阶段不能为空");
        Customer customer = requireCustomerMapper().selectOne(new QueryWrapper<Customer>()
                .eq("tenant_id", tenantId).eq("id", customerId));
        if (customer == null || !tenantId.equals(customer.getTenantId())) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        if ("member".equals(roleCode) && !actorUserId.equals(customer.getOwnerUserId())) {
            throw new IllegalArgumentException("无权推进该客户成功阶段");
        }
        requireCustomerMapper().update(null, new UpdateWrapper<Customer>()
                .eq("tenant_id", tenantId).eq("id", customerId).set("lifecycle_stage", stage));
        CustomerLifecycleHistoryMapper historyMapper = lifecycleHistoryMapperProvider == null
                ? null : lifecycleHistoryMapperProvider.getIfAvailable();
        if (historyMapper != null) {
            historyMapper.insert(new CustomerLifecycleHistory(null, tenantId, customerId,
                    customer.getLifecycleStage(), stage, actorUserId, requiredString(reason, "阶段推进原因不能为空")));
        }
        writeAudit(tenantId, actorUserId, "customer_success.stage_advanced",
                "客户 " + customerId + " 推进到 " + stage);
        return row("customerId", customerId, "lifecycleStage", stage, "reason", reason);
    }

    private List<Map<String, Object>> actionChecklist() {
        return Arrays.asList(
                row("code", "confirm_decision_chain", "label", "确认续约决策链", "description", "补齐联系人和决策信息", "dueDays", 1),
                row("code", "review_usage_value", "label", "复盘使用价值", "description", "整理客户已获得价值", "dueDays", 2),
                row("code", "resolve_open_ticket", "label", "清理未结工单", "description", "优先处理续约前阻塞问题", "dueDays", 3),
                row("code", "prepare_renewal_offer", "label", "准备续约方案", "description", "形成站内续约跟进计划", "dueDays", 5));
    }

    private boolean isTargetCustomer(Customer customer, Long tenantId, Long ownerScope) {
        return customer != null && tenantId.equals(customer.getTenantId())
                && (ownerScope == null || ownerScope.equals(customer.getOwnerUserId()))
                && ("risk".equals(customer.getLifecycleStage()) || "renewal_review".equals(customer.getLifecycleStage()));
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    private FollowTaskMapper requireFollowTaskMapper() {
        FollowTaskMapper mapper = followTaskMapperProvider == null ? null : followTaskMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("跟进任务组件不可用");
        }
        return mapper;
    }

    private String requiredString(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private Long optionalLong(Map<String, Object> filters, String key) {
        if (filters == null || filters.get(key) == null || String.valueOf(filters.get(key)).trim().isEmpty()) {
            return null;
        }
        return Long.valueOf(String.valueOf(filters.get(key)).trim());
    }

    private long longValue(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : Long.valueOf(String.valueOf(value));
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
