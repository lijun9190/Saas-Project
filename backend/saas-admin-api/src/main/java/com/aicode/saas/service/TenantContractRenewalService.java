package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.TenantCrmSettingMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.TenantCrmSetting;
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
 * 合同续约服务，负责到期合同提醒和从合同生成续约商机。
 */
@Service
public class TenantContractRenewalService {
    private static final int DEFAULT_RENEWAL_REMINDER_DAYS = 30;

    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<TenantCrmSettingMapper> tenantCrmSettingMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private ObjectProvider<TenantAutomationExecutionService> automationExecutionServiceProvider;
    private TenantAutomationExecutionService automationExecutionService;

    /**
     * 注入续约依赖，合同、任务和续约商机都必须限定当前租户。
     */
    @Autowired
    public TenantContractRenewalService(ObjectProvider<ContractMapper> contractMapperProvider,
                                        ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                        ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                        ObjectProvider<TenantCrmSettingMapper> tenantCrmSettingMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.contractMapperProvider = contractMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.tenantCrmSettingMapperProvider = tenantCrmSettingMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 注入自动化执行器，合同到期只触发站内规则动作，不触发外部消息系统。
     */
    @Autowired(required = false)
    public void setAutomationExecutionServiceProvider(
            ObjectProvider<TenantAutomationExecutionService> automationExecutionServiceProvider) {
        this.automationExecutionServiceProvider = automationExecutionServiceProvider;
    }

    /**
     * 测试入口直接注入执行器，生产环境通过 ObjectProvider 延迟获取以避免 Bean 循环依赖。
     */
    public void setAutomationExecutionService(TenantAutomationExecutionService automationExecutionService) {
        this.automationExecutionService = automationExecutionService;
    }

    /**
     * 查询即将到期合同，提醒窗口复用租户预计成交提醒天数配置。
     */
    public List<Map<String, Object>> expiringContracts(Long tenantId, Long currentUserId, String roleCode) {
        int reminderDays = contractRenewalReminderDays(tenantId);
        LocalDate today = LocalDate.now();
        LocalDate end = today.plusDays(reminderDays);
        List<Contract> contracts = requireContractMapper().selectList(new QueryWrapper<Contract>()
                .eq("tenant_id", tenantId)
                .eq("contract_status", "active"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (contracts == null) {
            return rows;
        }
        for (Contract contract : contracts) {
            if (isExpiringContract(contract, tenantId, today, end)) {
                rows.add(contractRow(contract, reminderDays));
            }
        }
        return rows;
    }

    /**
     * 为即将到期合同创建续约跟进任务，任务来源对象为 contract。
     */
    public Map<String, Object> createRenewalFollowTasks(Long tenantId, Long actorUserId) {
        List<Map<String, Object>> contracts = expiringContracts(tenantId, actorUserId, "owner");
        int createdCount = 0;
        for (Map<String, Object> row : contracts) {
            FollowTask task = new FollowTask(null, tenantId, actorUserId, "contract",
                    (Long) row.get("id"), "合同续约提醒",
                    "合同 " + row.get("contractNo") + " 即将到期，请推进续约",
                    LocalDate.now().atTime(18, 0));
            requireFollowTaskMapper().insert(task);
            triggerContractExpiringAutomation(tenantId, actorUserId, row);
            createdCount++;
        }
        writeAudit(tenantId, actorUserId, "contract.renewal_tasks_created", "生成续约提醒 " + createdCount + " 条");
        return row("createdCount", createdCount, "contracts", contracts);
    }

    /**
     * 从合同生成续约商机，金额、客户和负责人从原合同继承。
     */
    public Map<String, Object> createRenewalOpportunity(Long tenantId, Long actorUserId, Long contractId) {
        Contract contract = requireContractMapper().selectOne(new QueryWrapper<Contract>()
                .eq("tenant_id", tenantId)
                .eq("id", contractId)
                .eq("contract_status", "active"));
        if (contract == null) {
            throw new IllegalArgumentException("合同不存在或不属于当前企业");
        }
        Opportunity opportunity = new Opportunity(null, tenantId, contract.getCustomerId(),
                contract.getContractName() + "续约商机", actorUserId,
                contract.getAmountCent() == null ? 0 : contract.getAmountCent().intValue(),
                "qualified", contract.getExpireDate() == null ? null : contract.getExpireDate().plusDays(30), null);
        requireOpportunityMapper().insert(opportunity);
        writeAudit(tenantId, actorUserId, "contract.renewal_opportunity_created",
                "合同 " + contractId + " 生成续约商机");
        return row("sourceContractId", contractId, "opportunityId", opportunity.getId(),
                "customerId", contract.getCustomerId(), "amountCent", contract.getAmountCent());
    }

    private boolean isExpiringContract(Contract contract, Long tenantId, LocalDate start, LocalDate end) {
        return contract != null && tenantId.equals(contract.getTenantId())
                && "active".equals(contract.getContractStatus())
                && contract.getExpireDate() != null
                && !contract.getExpireDate().isBefore(start)
                && !contract.getExpireDate().isAfter(end);
    }

    private Map<String, Object> contractRow(Contract contract, int reminderDays) {
        return row("id", contract.getId(), "customerId", contract.getCustomerId(),
                "contractNo", contract.getContractNo(), "contractName", contract.getContractName(),
                "amountCent", contract.getAmountCent(), "expireDate", contract.getExpireDate(),
                "daysToExpire", java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), contract.getExpireDate()),
                "reminderDays", reminderDays);
    }

    /**
     * 合同临期事实来自合同表和当前操作人，避免把合同正文或外部沟通信息写入自动化日志。
     */
    private void triggerContractExpiringAutomation(Long tenantId, Long actorUserId, Map<String, Object> contractRow) {
        TenantAutomationExecutionService executionService = automationExecutionService();
        if (executionService == null) {
            return;
        }
        Long contractId = (Long) contractRow.get("id");
        executionService.executeObjectTriggeredRules(tenantId, actorUserId,
                "contract_expiring", "contract", contractId, row(
                        "ownerUserId", actorUserId,
                        "amountCent", contractRow.get("amountCent")
                ));
    }

    /**
     * 延迟获取自动化执行器，避免合同续约服务和自动化执行器互相提前创建。
     */
    private TenantAutomationExecutionService automationExecutionService() {
        if (automationExecutionService != null) {
            return automationExecutionService;
        }
        return automationExecutionServiceProvider == null ? null : automationExecutionServiceProvider.getIfAvailable();
    }

    private int contractRenewalReminderDays(Long tenantId) {
        TenantCrmSettingMapper mapper = tenantCrmSettingMapperProvider == null ? null : tenantCrmSettingMapperProvider.getIfAvailable();
        TenantCrmSetting setting = mapper == null ? null : mapper.selectOne(new QueryWrapper<TenantCrmSetting>().eq("tenant_id", tenantId));
        Integer days = setting == null ? null : setting.getOpportunityCloseReminderDays();
        return days == null || days <= 0 ? DEFAULT_RENEWAL_REMINDER_DAYS : days;
    }

    private ContractMapper requireContractMapper() {
        ContractMapper mapper = contractMapperProvider == null ? null : contractMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("合同组件不可用");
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

    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机组件不可用");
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
