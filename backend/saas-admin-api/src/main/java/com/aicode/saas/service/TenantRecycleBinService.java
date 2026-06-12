package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.RecycleBinRecordMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.RecycleBinRecord;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户回收站服务，负责保存删除快照并通过对象恢复器重建真实业务对象。
 */
@Service
public class TenantRecycleBinService {
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();
    private static final List<String> RESTORABLE_TYPES = Arrays.asList("customer", "lead", "opportunity");
    private final ObjectProvider<RecycleBinRecordMapper> recycleBinRecordMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入回收站、核心对象和审计 Mapper，恢复过程在同一事务内完成。
     */
    @Autowired
    public TenantRecycleBinService(ObjectProvider<RecycleBinRecordMapper> recycleBinRecordMapperProvider,
                                   ObjectProvider<CustomerMapper> customerMapperProvider,
                                   ObjectProvider<LeadMapper> leadMapperProvider,
                                   ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                   ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.recycleBinRecordMapperProvider = recycleBinRecordMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 将对象快照放入回收站，首批对象必须提供可用于重建的受控 JSON 快照。
     */
    public Map<String, Object> moveToRecycleBin(Long tenantId, Long actorUserId, String objectType,
                                                Long objectId, String snapshotJson) {
        String normalizedType = normalizeType(objectType);
        if (objectId == null || objectId <= 0L) {
            throw new IllegalArgumentException("回收对象ID不能为空");
        }
        Map<String, Object> snapshot = parseSnapshot(snapshotJson);
        snapshot.put("id", objectId);
        snapshot.put("tenantId", tenantId);
        RecycleBinRecord record = new RecycleBinRecord(null, tenantId, normalizedType, objectId,
                toJson(snapshot), actorUserId);
        requireRecycleBinMapper().insert(record);
        writeAudit(tenantId, actorUserId, "recycle_bin.created", normalizedType, objectId,
                "对象已进入回收站，等待业务对象删除后可执行恢复", "high");
        return row("recordId", record.getId(), "objectType", normalizedType, "objectId", objectId,
                "status", record.getStatus(), "restorable", true);
    }

    /**
     * 查询租户回收站列表，返回安全对象摘要、恢复能力和冲突说明。
     */
    public List<Map<String, Object>> records(Long tenantId) {
        List<RecycleBinRecord> records = requireRecycleBinMapper().selectList(
                new QueryWrapper<RecycleBinRecord>().eq("tenant_id", tenantId).orderByDesc("deleted_at"));
        List<Map<String, Object>> result = new ArrayList<>();
        if (records == null) {
            return result;
        }
        for (RecycleBinRecord record : records) {
            Map<String, Object> snapshot = parseSnapshot(record.getSnapshotJson());
            result.add(row("recordId", record.getId(), "objectType", record.getObjectType(),
                    "objectId", record.getObjectId(), "objectSummary", objectSummary(snapshot),
                    "status", record.getStatus(), "deletedAt", record.getDeletedAt(),
                    "restoredAt", record.getRestoredAt(), "restorable",
                    "deleted".equals(record.getStatus()) && RESTORABLE_TYPES.contains(record.getObjectType()),
                    "impactScope", impactScope(record.getObjectType()),
                    "auditObjectType", "recycle_bin"));
        }
        return result;
    }

    /**
     * 恢复真实业务对象；对象已存在、唯一键冲突或必要关联缺失时保持回收站状态不变。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> restore(Long tenantId, Long actorUserId, Long recordId) {
        RecycleBinRecord record = requireRecycleBinMapper().selectOne(new QueryWrapper<RecycleBinRecord>()
                .eq("tenant_id", tenantId).eq("id", recordId).eq("status", "deleted"));
        if (record == null) {
            throw new IllegalArgumentException("回收站记录不存在或已恢复");
        }
        Map<String, Object> snapshot = parseSnapshot(record.getSnapshotJson());
        try {
            restoreObject(record, snapshot);
        } catch (RuntimeException ex) {
            writeAudit(tenantId, actorUserId, "recycle_bin.restore_conflict", record.getObjectType(),
                    record.getObjectId(), safe(ex.getMessage()), "high");
            throw ex;
        }
        record.markRestored(actorUserId);
        requireRecycleBinMapper().updateById(record);
        writeAudit(tenantId, actorUserId, "recycle_bin.restored", record.getObjectType(),
                record.getObjectId(), "业务对象已从受控快照恢复", "high");
        return row("recordId", recordId, "status", record.getStatus(), "objectType", record.getObjectType(),
                "objectId", record.getObjectId(), "restored", true,
                "impactScope", impactScope(record.getObjectType()), "auditAction", "recycle_bin.restored");
    }

    /**
     * 按对象类型分派恢复器，未知对象不能只修改回收站状态。
     */
    private void restoreObject(RecycleBinRecord record, Map<String, Object> snapshot) {
        if ("customer".equals(record.getObjectType())) {
            restoreCustomer(record, snapshot);
            return;
        }
        if ("lead".equals(record.getObjectType())) {
            restoreLead(record, snapshot);
            return;
        }
        if ("opportunity".equals(record.getObjectType())) {
            restoreOpportunity(record, snapshot);
            return;
        }
        throw new IllegalArgumentException("该对象类型暂不支持恢复");
    }

    /**
     * 从快照重建客户，客户编号冲突由数据库唯一键和对象存在校验共同阻断。
     */
    private void restoreCustomer(RecycleBinRecord record, Map<String, Object> snapshot) {
        CustomerMapper mapper = requireCustomerMapper();
        assertObjectMissing(mapper.selectById(record.getObjectId()), "客户已存在，不能覆盖恢复");
        Customer customer = new Customer(record.getObjectId(), record.getTenantId(),
                required(snapshot, "customerNo", "客户编号缺失"),
                required(snapshot, "name", "客户名称缺失"),
                optionalLong(snapshot.get("ownerUserId")), optionalLong(snapshot.get("sourceLeadId")),
                optional(snapshot.get("contactName")));
        customer.updatePriority(defaultText(snapshot.get("priority"), "normal"));
        customer.updateProfile(optional(snapshot.get("industry")), optional(snapshot.get("region")),
                optional(snapshot.get("companySize")), optional(snapshot.get("customerType")),
                optional(snapshot.get("lifecycleStage")), optional(snapshot.get("source")),
                optionalDateTime(snapshot.get("lastDealAt")), optional(snapshot.get("healthStatus")));
        customer.updateVisitLocation(optional(snapshot.get("address")), optional(snapshot.get("longitude")),
                optional(snapshot.get("latitude")));
        if (mapper.insert(customer) != 1) {
            throw new IllegalStateException("客户恢复写入失败");
        }
    }

    /**
     * 从快照重建线索，联系方式和归因字段通过领域方法恢复。
     */
    private void restoreLead(RecycleBinRecord record, Map<String, Object> snapshot) {
        LeadMapper mapper = requireLeadMapper();
        assertObjectMissing(mapper.selectById(record.getObjectId()), "线索已存在，不能覆盖恢复");
        Lead lead = new Lead(record.getObjectId(), record.getTenantId(),
                required(snapshot, "name", "线索名称缺失"),
                defaultText(snapshot.get("source"), "manual"), optionalLong(snapshot.get("ownerUserId")));
        lead.updateContactInfo(optional(snapshot.get("phone")), optional(snapshot.get("email")));
        lead.updateImportProfile(optional(snapshot.get("company")), optional(snapshot.get("remark")));
        lead.updateAttribution(optional(snapshot.get("channel")), optional(snapshot.get("campaign")),
                optional(snapshot.get("utmSource")), optional(snapshot.get("utmMedium")),
                optional(snapshot.get("utmCampaign")), optional(snapshot.get("utmContent")),
                optional(snapshot.get("utmTerm")));
        String status = optional(snapshot.get("status"));
        if (status != null && !"converted".equals(status)) {
            lead.changeStatus(status);
        }
        if (mapper.insert(lead) != 1) {
            throw new IllegalStateException("线索恢复写入失败");
        }
    }

    /**
     * 从快照重建商机，恢复前必须确认所属客户仍在当前租户内。
     */
    private void restoreOpportunity(RecycleBinRecord record, Map<String, Object> snapshot) {
        OpportunityMapper mapper = requireOpportunityMapper();
        assertObjectMissing(mapper.selectById(record.getObjectId()), "商机已存在，不能覆盖恢复");
        Long customerId = requiredLong(snapshot.get("customerId"), "商机关联客户缺失");
        Customer customer = requireCustomerMapper().selectOne(new QueryWrapper<Customer>()
                .eq("tenant_id", record.getTenantId()).eq("id", customerId));
        if (customer == null) {
            throw new IllegalStateException("商机关联客户不存在，请先恢复客户");
        }
        Opportunity opportunity = new Opportunity(record.getObjectId(), record.getTenantId(), customerId,
                required(snapshot, "name", "商机名称缺失"), optionalLong(snapshot.get("ownerUserId")),
                optionalInteger(snapshot.get("amountCent")), defaultText(snapshot.get("stage"), "qualified"),
                optionalDate(snapshot.get("expectedCloseDate")), optionalDateTime(snapshot.get("nextFollowAt")));
        opportunity.usePipeline(defaultText(snapshot.get("pipelineCode"), "default"));
        opportunity.updateImportProfile(optional(snapshot.get("source")), optional(snapshot.get("remark")));
        if (mapper.insert(opportunity) != 1) {
            throw new IllegalStateException("商机恢复写入失败");
        }
    }

    private void assertObjectMissing(Object value, String message) {
        if (value != null) {
            throw new IllegalStateException(message);
        }
    }

    private String normalizeType(String objectType) {
        String type = objectType == null ? "" : objectType.trim().toLowerCase();
        if (!RESTORABLE_TYPES.contains(type)) {
            throw new IllegalArgumentException("首批回收站仅支持客户、线索和商机");
        }
        return type;
    }

    private String impactScope(String objectType) {
        if ("customer".equals(objectType)) {
            return "恢复客户主记录；商机等关联对象需按依赖顺序单独恢复";
        }
        if ("opportunity".equals(objectType)) {
            return "恢复商机主记录，要求关联客户已存在";
        }
        return "恢复线索主记录，历史转化结果不自动覆盖";
    }

    private String objectSummary(Map<String, Object> snapshot) {
        String name = optional(snapshot.get("name"));
        String no = optional(snapshot.get("customerNo"));
        return safe(name == null ? no == null ? "对象快照" : no : name);
    }

    private Map<String, Object> parseSnapshot(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new LinkedHashMap<>();
        }
        try {
            return JSON_MAPPER.readValue(json, new TypeReference<Map<String, Object>>() { });
        } catch (Exception ex) {
            throw new IllegalArgumentException("回收站对象快照不是有效 JSON");
        }
    }

    private String toJson(Map<String, Object> snapshot) {
        try {
            return JSON_MAPPER.writeValueAsString(snapshot);
        } catch (Exception ex) {
            throw new IllegalArgumentException("回收站对象快照序列化失败");
        }
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String objectType,
                            Long objectId, String detail, String riskLevel) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            AuditLog log = new AuditLog(null, tenantId, actorUserId, action, safe(detail));
            log.markObject(objectType, objectId, riskLevel);
            mapper.insert(log);
        }
    }

    private String required(Map<String, Object> data, String key, String message) {
        String value = optional(data.get(key));
        if (value == null) {
            throw new IllegalArgumentException(message);
        }
        return value;
    }

    private Long requiredLong(Object value, String message) {
        Long result = optionalLong(value);
        if (result == null) {
            throw new IllegalArgumentException(message);
        }
        return result;
    }

    private Long optionalLong(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : Long.valueOf(String.valueOf(value));
    }

    private Integer optionalInteger(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? 0 : Integer.valueOf(String.valueOf(value));
    }

    private String optional(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : String.valueOf(value).trim();
    }

    private String defaultText(Object value, String fallback) {
        String text = optional(value);
        return text == null ? fallback : text;
    }

    private LocalDate optionalDate(Object value) {
        String text = optional(value);
        return text == null ? null : LocalDate.parse(text);
    }

    private LocalDateTime optionalDateTime(Object value) {
        String text = optional(value);
        return text == null ? null : LocalDateTime.parse(text);
    }

    private String safe(String value) {
        if (value == null) {
            return "";
        }
        String text = value.replaceAll("1[3-9]\\d{9}", "[手机号已脱敏]")
                .replaceAll("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}", "[邮箱已脱敏]");
        return text.length() <= 500 ? text : text.substring(0, 500);
    }

    private RecycleBinRecordMapper requireRecycleBinMapper() {
        RecycleBinRecordMapper mapper = recycleBinRecordMapperProvider == null ? null : recycleBinRecordMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("回收站组件不可用");
        }
        return mapper;
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户恢复组件不可用");
        }
        return mapper;
    }

    private LeadMapper requireLeadMapper() {
        LeadMapper mapper = leadMapperProvider == null ? null : leadMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("线索恢复组件不可用");
        }
        return mapper;
    }

    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机恢复组件不可用");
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
