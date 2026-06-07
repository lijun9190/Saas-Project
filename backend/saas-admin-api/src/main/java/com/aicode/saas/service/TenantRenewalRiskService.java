package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.RenewalRiskHandleRecordMapper;
import com.aicode.saas.module.crm.model.RenewalRiskHandleRecord;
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
 * 续约风险服务，作为风险预警入口复用客户健康度统一读模型，避免续约口径分叉。
 */
@Service
public class TenantRenewalRiskService {
    private final ObjectProvider<TenantCustomerHealthService> customerHealthServiceProvider;
    private TenantAutomationExecutionService automationExecutionService;
    private RenewalRiskHandleRecordMapper renewalRiskHandleRecordMapper;
    private TenantBusinessRuleConfigService tenantBusinessRuleConfigService;

    /**
     * 注入客户健康度服务，续约风险第一版只做站内识别，不接入外部消息或真实支付。
     */
    @Autowired
    public TenantRenewalRiskService(ObjectProvider<TenantCustomerHealthService> customerHealthServiceProvider) {
        this.customerHealthServiceProvider = customerHealthServiceProvider;
    }

    /**
     * 注入自动化执行器，高风险续约提醒和待办统一复用自动化动作级幂等保护。
     */
    @Autowired(required = false)
    public void setAutomationExecutionService(TenantAutomationExecutionService automationExecutionService) {
        this.automationExecutionService = automationExecutionService;
    }

    /**
     * 注入续约风险处理记录 Mapper，用于人工处理状态闭环和工作台统计。
     */
    @Autowired(required = false)
    public void setRenewalRiskHandleRecordMapper(RenewalRiskHandleRecordMapper renewalRiskHandleRecordMapper) {
        this.renewalRiskHandleRecordMapper = renewalRiskHandleRecordMapper;
    }

    /**
     * 注入租户业务规则服务，用于续约风险默认提醒窗口读取。
     */
    @Autowired(required = false)
    public void setTenantBusinessRuleConfigService(TenantBusinessRuleConfigService tenantBusinessRuleConfigService) {
        this.tenantBusinessRuleConfigService = tenantBusinessRuleConfigService;
    }

    /**
     * 查询续约风险列表，所有租户和负责人范围由健康度读模型继续收敛。
     */
    public List<Map<String, Object>> renewalRisks(Long tenantId, Long currentUserId,
                                                  String roleCode, Map<String, Object> filters) {
        return requireCustomerHealthService().renewalRisks(tenantId, currentUserId, roleCode,
                renewalRiskFilters(tenantId, filters));
    }

    /**
     * 合并续约风险筛选条件，调用方未传窗口时使用当前租户业务规则默认值。
     */
    private Map<String, Object> renewalRiskFilters(Long tenantId, Map<String, Object> filters) {
        Map<String, Object> merged = new LinkedHashMap<>();
        if (filters != null) {
            merged.putAll(filters);
        }
        if (!merged.containsKey("expireWindowDays") && tenantBusinessRuleConfigService != null) {
            merged.put("expireWindowDays", tenantBusinessRuleConfigService.intValue(tenantId, "renewal_reminder_days"));
        }
        return merged;
    }

    /**
     * 触发高风险续约客户的站内动作，通知和待办由自动化执行器真实落库并处理重复保护。
     */
    public Map<String, Object> triggerHighRiskRenewalActions(Long tenantId, Long currentUserId,
                                                             String roleCode, Map<String, Object> filters) {
        TenantAutomationExecutionService executionService = requireAutomationExecutionService();
        List<Map<String, Object>> risks = renewalRisks(tenantId, currentUserId, roleCode, filters);
        int triggeredCount = 0;
        List<Map<String, Object>> triggeredRisks = new ArrayList<>();
        for (Map<String, Object> risk : risks) {
            if (!"high".equals(String.valueOf(risk.get("riskLevel")))) {
                continue;
            }
            Long customerId = longValue(risk.get("customerId"));
            if (customerId == null) {
                continue;
            }
            executionService.executeObjectTriggeredRules(tenantId, currentUserId,
                    "renewal_risk_high", "customer", customerId, renewalRiskFacts(risk));
            triggeredRisks.add(row("customerId", customerId, "riskWindowKey", riskWindowKey(risk)));
            triggeredCount++;
        }
        return row("triggeredCount", triggeredCount, "risks", triggeredRisks);
    }

    /**
     * 标记续约风险处理状态，同一客户同一窗口更新同一条记录，新窗口重新生成处理记录。
     */
    public Map<String, Object> markRiskHandlingStatus(Long tenantId, Long actorUserId, Long customerId,
                                                      String riskWindowKey, String status, String remark) {
        validateRiskStatus(status);
        RenewalRiskHandleRecordMapper mapper = requireRenewalRiskHandleRecordMapper();
        RenewalRiskHandleRecord existing = mapper.selectOne(new QueryWrapper<RenewalRiskHandleRecord>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .eq("risk_window_key", riskWindowKey));
        if (existing == null) {
            RenewalRiskHandleRecord record = new RenewalRiskHandleRecord(null, tenantId, customerId,
                    riskWindowKey, null, status, actorUserId, remark);
            mapper.insert(record);
            return riskHandleRow(record);
        }
        existing.updateStatus(status, actorUserId, remark);
        mapper.updateById(existing);
        return riskHandleRow(existing);
    }

    /**
     * 读取当前租户风险处理记录，供客户成功工作台统计未处理和已处理风险。
     */
    public List<RenewalRiskHandleRecord> riskHandleRecords(Long tenantId) {
        RenewalRiskHandleRecordMapper mapper = renewalRiskHandleRecordMapper;
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<RenewalRiskHandleRecord> rows = mapper.selectList(new QueryWrapper<RenewalRiskHandleRecord>()
                .eq("tenant_id", tenantId));
        return rows == null ? new ArrayList<RenewalRiskHandleRecord>() : rows;
    }

    /**
     * 组装自动化 facts，只保留风险摘要、负责人和关联业务对象，避免泄露文件路径或配置内容。
     */
    private Map<String, Object> renewalRiskFacts(Map<String, Object> risk) {
        return row("ownerUserId", risk.get("ownerUserId"),
                "riskLevel", risk.get("riskLevel"),
                "riskAmountCent", risk.get("riskAmountCent"),
                "riskWindowKey", riskWindowKey(risk),
                "reasonCodes", reasonCodes(risk.get("riskReasons")));
    }

    private List<String> reasonCodes(Object reasons) {
        List<String> codes = new ArrayList<>();
        if (!(reasons instanceof List<?>)) {
            return codes;
        }
        for (Object item : (List<?>) reasons) {
            if (item instanceof Map<?, ?> && ((Map<?, ?>) item).get("code") != null) {
                codes.add(String.valueOf(((Map<?, ?>) item).get("code")));
            }
        }
        return codes;
    }

    private String riskWindowKey(Map<String, Object> risk) {
        return String.valueOf(risk.get("customerId")) + ":" + LocalDate.now().withDayOfMonth(1);
    }

    /**
     * 获取客户健康度服务，缺失时直接暴露组件装配问题，避免风险预警静默返回空数据。
     */
    private TenantCustomerHealthService requireCustomerHealthService() {
        TenantCustomerHealthService service = customerHealthServiceProvider == null
                ? null : customerHealthServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("客户健康度组件不可用");
        }
        return service;
    }

    private TenantAutomationExecutionService requireAutomationExecutionService() {
        if (automationExecutionService == null) {
            throw new IllegalStateException("自动化执行组件不可用");
        }
        return automationExecutionService;
    }

    private RenewalRiskHandleRecordMapper requireRenewalRiskHandleRecordMapper() {
        if (renewalRiskHandleRecordMapper == null) {
            throw new IllegalStateException("续约风险处理记录组件不可用");
        }
        return renewalRiskHandleRecordMapper;
    }

    private void validateRiskStatus(String status) {
        if (!"processing".equals(status) && !"resolved".equals(status) && !"ignored".equals(status)) {
            throw new IllegalArgumentException("风险处理状态不支持");
        }
    }

    private Map<String, Object> riskHandleRow(RenewalRiskHandleRecord record) {
        return row("customerId", record.getCustomerId(),
                "riskWindowKey", record.getRiskWindowKey(),
                "status", record.getStatus(),
                "handledByUserId", record.getHandledByUserId(),
                "handledAt", record.getHandledAt(),
                "remark", record.getRemark());
    }

    private Long longValue(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof Number ? ((Number) value).longValue() : Long.valueOf(String.valueOf(value));
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
