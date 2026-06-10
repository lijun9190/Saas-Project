package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.TenantImportBatchMapper;
import com.aicode.saas.module.crm.mapper.TenantImportJobMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.TenantImportBatch;
import com.aicode.saas.module.crm.model.TenantImportJob;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeMap;

/**
 * 租户导入批次回滚服务，负责按导入任务撤销本批新建且未被后续引用的数据。
 */
@Service
public class TenantImportRollbackService {
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();
    private static final List<String> ROLLBACK_OBJECT_TYPES = Arrays.asList(
            "follow_record", "visit", "ticket", "contract", "opportunity", "lead", "contact", "customer");

    private final ObjectProvider<TenantImportJobMapper> jobMapperProvider;
    private final ObjectProvider<TenantImportBatchMapper> batchMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<ContactMapper> contactMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<TicketMapper> ticketMapperProvider;
    private final ObjectProvider<VisitPlanMapper> visitPlanMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<TenantImportAuditService> importAuditServiceProvider;
    private final ObjectProvider<TenantActionPermissionService> actionPermissionServiceProvider;

    /**
     * 注入任务、批次、CRM 对象 Mapper 和导入审计服务，回滚必须保持租户边界和审计链路。
     */
    @Autowired
    public TenantImportRollbackService(ObjectProvider<TenantImportJobMapper> jobMapperProvider,
                                       ObjectProvider<TenantImportBatchMapper> batchMapperProvider,
                                       ObjectProvider<CustomerMapper> customerMapperProvider,
                                       ObjectProvider<ContactMapper> contactMapperProvider,
                                       ObjectProvider<LeadMapper> leadMapperProvider,
                                       ObjectProvider<OpportunityMapper> opportunityImportServiceProvider,
                                       ObjectProvider<ContractMapper> contractMapperProvider,
                                       ObjectProvider<TicketMapper> ticketMapperProvider,
                                       ObjectProvider<VisitPlanMapper> visitPlanMapperProvider,
                                       ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                       ObjectProvider<TenantImportAuditService> importAuditServiceProvider,
                                       ObjectProvider<TenantActionPermissionService> actionPermissionServiceProvider) {
        this.jobMapperProvider = jobMapperProvider;
        this.batchMapperProvider = batchMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.contactMapperProvider = contactMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.opportunityMapperProvider = opportunityImportServiceProvider;
        this.contractMapperProvider = contractMapperProvider;
        this.ticketMapperProvider = ticketMapperProvider;
        this.visitPlanMapperProvider = visitPlanMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.importAuditServiceProvider = importAuditServiceProvider;
        this.actionPermissionServiceProvider = actionPermissionServiceProvider;
    }

    /**
     * 预览导入任务回滚影响，返回可回滚对象、阻止数量和不可回滚原因。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> previewRollback(Long tenantId, Long actorUserId, String roleCode, Long jobId) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作人不能为空");
        requirePositive(jobId, "导入任务不能为空");
        requireAction(tenantId, actorUserId, roleCode, "import.rollback.preview", jobId);
        TenantImportJob job = loadJob(tenantId, jobId);
        RollbackPlan plan = rollbackPlan(job);
        String status = TenantImportStatus.rollbackPreviewStatus(plan.blockedRecords.size());
        TenantImportStatus.requireTransition(job.getStatus(), status);
        job.markStatus(status);
        requireJobMapper().updateById(job);
        syncBatchesStatus(tenantId, job.getId(), status);
        return rollbackPreviewResult(job, plan, status);
    }

    /**
     * 兼容旧回滚执行入口，旧入口缺少确认预览信息，因此统一拒绝以避免绕过受控回滚确认。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> rollbackJob(Long tenantId, Long actorUserId, String roleCode, Long jobId) {
        return rollbackJob(tenantId, actorUserId, roleCode, jobId, null);
    }

    /**
     * 执行导入任务回滚，必须携带前端回传的后端预览签名，并在删除前重新计算影响范围。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> rollbackJob(Long tenantId, Long actorUserId, String roleCode, Long jobId,
                                           Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作人不能为空");
        requirePositive(jobId, "导入任务不能为空");
        requireAction(tenantId, actorUserId, roleCode, "import.rollback.execute", jobId);
        Map<String, Object> confirmedPreview = confirmedPreview(body);
        TenantImportJob job = loadJob(tenantId, jobId);
        requireRollbackPreviewStatus(job);
        RollbackPlan plan = rollbackPlan(job);
        if (!plan.blockedRecords.isEmpty()) {
            throw new IllegalStateException("当前影响范围存在不可回滚对象，请重新预览后再执行");
        }
        Map<String, Object> currentPreview = rollbackPreviewResult(job, plan,
                TenantImportJobService.STATUS_ROLLBACK_PREVIEW);
        requireConfirmedPreviewMatches(confirmedPreview, currentPreview);
        TenantImportStatus.requireTransition(job.getStatus(), TenantImportJobService.STATUS_ROLLED_BACK);
        for (ImportedRecord record : plan.rollbackableRecords) {
            int deletedRows = deleteRecord(tenantId, record);
            if (deletedRows != 1) {
                throw new IllegalStateException("回滚删除失败，请重新预览后重试");
            }
            requireImportAuditService().recordImportRollbackObjectDeleted(tenantId, actorUserId, job.getId(),
                    record.objectType, record.objectId);
        }
        Map<String, Object> result = rollbackExecuteResult(job, plan);
        String resultJson = toJson(result);
        job.markImportResult(TenantImportJobService.STATUS_ROLLED_BACK, resultJson);
        requireJobMapper().updateById(job);
        syncBatches(tenantId, job.getId(), resultJson);
        requireImportAuditService().recordImportRollback(tenantId, actorUserId, job.getId(),
                plan.rollbackableRecords.size(), plan.blockedRecords.size());
        return result;
    }

    /**
     * 根据导入任务构造回滚计划，逐条判断对象是否被后续业务引用。
     */
    private RollbackPlan rollbackPlan(TenantImportJob job) {
        ensureRollbackableJob(job);
        RollbackPlan plan = new RollbackPlan();
        List<ImportedRecord> importedRecords = importedRecords(job);
        Collections.sort(importedRecords, new Comparator<ImportedRecord>() {
            @Override
            public int compare(ImportedRecord left, ImportedRecord right) {
                return Integer.compare(ROLLBACK_OBJECT_TYPES.indexOf(left.objectType),
                        ROLLBACK_OBJECT_TYPES.indexOf(right.objectType));
            }
        });
        Map<String, Set<Long>> batchObjectIds = batchObjectIds(importedRecords);
        for (ImportedRecord record : importedRecords) {
            String reason = nonRollbackReason(job.getTenantId(), record, batchObjectIds);
            if (reason == null) {
                plan.rollbackableRecords.add(record);
            } else {
                plan.blockedRecords.add(record);
                plan.nonRollbackReasons.add(row("objectType", record.objectType,
                        "objectId", record.objectId,
                        "reason", reason));
            }
            plan.incrementObjectCount(record.objectType);
        }
        return plan;
    }

    /**
     * 构造回滚预览结果。
     */
    private Map<String, Object> rollbackPreviewResult(TenantImportJob job, RollbackPlan plan, String status) {
        return row("tenantId", job.getTenantId(),
                "jobId", job.getId(),
                "status", status,
                "objectType", job.getObjectType(),
                "totalCount", plan.totalCount(),
                "rollbackableCount", plan.rollbackableRecords.size(),
                "blockedCount", plan.blockedRecords.size(),
                "objectCounts", plan.objectCounts,
                "nonRollbackReasons", plan.nonRollbackReasons,
                "confirmationRequired", true,
                "previewSignature", previewSignature(job, plan, status),
                "previewGeneratedAt", LocalDateTime.now().toString());
    }

    /**
     * 构造回滚执行结果，状态固定为 rolled_back 并保留被阻止原因。
     */
    private Map<String, Object> rollbackExecuteResult(TenantImportJob job, RollbackPlan plan) {
        return row("tenantId", job.getTenantId(),
                "jobId", job.getId(),
                "status", TenantImportJobService.STATUS_ROLLED_BACK,
                "rolledBackCount", plan.rollbackableRecords.size(),
                "blockedCount", plan.blockedRecords.size(),
                "objectCounts", plan.objectCounts,
                "nonRollbackReasons", plan.nonRollbackReasons);
    }

    /**
     * 读取并校验回滚确认请求体，确认动作和确认预览缺一不可。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> confirmedPreview(Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("回滚执行需要确认预览");
        }
        if (!"ROLLBACK_IMPORT_JOB".equals(String.valueOf(body.get("confirmAction")))) {
            throw new IllegalArgumentException("回滚确认动作无效");
        }
        Object confirmedPreview = body.get("confirmedPreview");
        if (!(confirmedPreview instanceof Map)) {
            throw new IllegalArgumentException("回滚执行需要确认预览");
        }
        return (Map<String, Object>) confirmedPreview;
    }

    /**
     * 执行回滚前强制要求任务已完成回滚预览，禁止从导入成功状态直接删除数据。
     */
    private void requireRollbackPreviewStatus(TenantImportJob job) {
        if (!TenantImportJobService.STATUS_ROLLBACK_PREVIEW.equals(job.getStatus())) {
            throw new IllegalStateException("导入任务必须先完成回滚预览");
        }
    }

    /**
     * 校验前端回传的确认预览与后端重新计算结果一致，任何漂移都要求重新预览。
     */
    private void requireConfirmedPreviewMatches(Map<String, Object> confirmedPreview,
                                                Map<String, Object> currentPreview) {
        String message = "回滚影响范围已变化，请重新预览后确认";
        if (!requiredLongValue(confirmedPreview.get("jobId"), message)
                .equals(requiredLongValue(currentPreview.get("jobId"), message))) {
            throw new IllegalStateException(message);
        }
        if (!requiredString(confirmedPreview.get("status"), message)
                .equals(requiredString(currentPreview.get("status"), message))) {
            throw new IllegalStateException(message);
        }
        if (requiredIntValue(confirmedPreview.get("totalCount"), message)
                != requiredIntValue(currentPreview.get("totalCount"), message)) {
            throw new IllegalStateException(message);
        }
        if (requiredIntValue(confirmedPreview.get("rollbackableCount"), message)
                != requiredIntValue(currentPreview.get("rollbackableCount"), message)) {
            throw new IllegalStateException(message);
        }
        if (requiredIntValue(confirmedPreview.get("blockedCount"), message)
                != requiredIntValue(currentPreview.get("blockedCount"), message)) {
            throw new IllegalStateException(message);
        }
        if (!normalizedObjectCounts(confirmedPreview.get("objectCounts"), message)
                .equals(normalizedObjectCounts(currentPreview.get("objectCounts"), message))) {
            throw new IllegalStateException(message);
        }
        if (!requiredString(confirmedPreview.get("previewSignature"), message)
                .equals(requiredString(currentPreview.get("previewSignature"), message))) {
            throw new IllegalStateException(message);
        }
    }

    /**
     * 生成后端回滚预览签名，签名只覆盖规范化影响范围，不包含生成时间。
     */
    private String previewSignature(TenantImportJob job, RollbackPlan plan, String status) {
        Map<String, Object> canonical = row("tenantId", job.getTenantId(),
                "jobId", job.getId(),
                "status", status,
                "objectType", job.getObjectType(),
                "totalCount", plan.totalCount(),
                "rollbackableCount", plan.rollbackableRecords.size(),
                "blockedCount", plan.blockedRecords.size(),
                "objectCounts", new TreeMap<>(plan.objectCounts),
                "records", signatureRecords(plan));
        return sha256Hex(toJson(canonical));
    }

    /**
     * 构造签名使用的规范化记录列表，按对象类型、编号和状态排序避免导入结果顺序影响签名。
     */
    private List<Map<String, Object>> signatureRecords(RollbackPlan plan) {
        List<Map<String, Object>> records = new ArrayList<>();
        for (ImportedRecord record : plan.rollbackableRecords) {
            records.add(row("objectType", record.objectType,
                    "objectId", record.objectId,
                    "state", "rollbackable"));
        }
        for (int i = 0; i < plan.blockedRecords.size(); i++) {
            ImportedRecord record = plan.blockedRecords.get(i);
            Object reason = i < plan.nonRollbackReasons.size()
                    ? plan.nonRollbackReasons.get(i).get("reason") : "";
            records.add(row("objectType", record.objectType,
                    "objectId", record.objectId,
                    "state", "blocked",
                    "reason", reason));
        }
        Collections.sort(records, new Comparator<Map<String, Object>>() {
            @Override
            public int compare(Map<String, Object> left, Map<String, Object> right) {
                return signatureRecordKey(left).compareTo(signatureRecordKey(right));
            }
        });
        return records;
    }

    /**
     * 构造单条记录的排序键，保持签名计算稳定。
     */
    private String signatureRecordKey(Map<String, Object> record) {
        return String.valueOf(record.get("objectType")) + "#"
                + String.valueOf(record.get("objectId")) + "#"
                + String.valueOf(record.get("state"));
    }

    /**
     * 使用 SHA-256 计算规范化预览文本摘要，避免前端伪造确认范围。
     */
    private String sha256Hex(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (byte value : bytes) {
                builder.append(String.format("%02x", value & 0xff));
            }
            return builder.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("回滚预览签名生成失败");
        }
    }

    /**
     * 读取必填 Long，用于确认预览字段对比。
     */
    private Long requiredLongValue(Object value, String message) {
        Long result = optionalLong(value);
        if (result == null) {
            throw new IllegalStateException(message);
        }
        return result;
    }

    /**
     * 读取必填 int，用于确认预览计数字段对比。
     */
    private int requiredIntValue(Object value, String message) {
        Long result = optionalLong(value);
        if (result == null || result > Integer.MAX_VALUE || result < Integer.MIN_VALUE) {
            throw new IllegalStateException(message);
        }
        return result.intValue();
    }

    /**
     * 规范化确认预览中的对象计数，兼容 JSON 数字反序列化产生的不同 Number 类型。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Integer> normalizedObjectCounts(Object value, String message) {
        if (!(value instanceof Map)) {
            throw new IllegalStateException(message);
        }
        Map<String, Integer> counts = new TreeMap<>();
        for (Map.Entry<Object, Object> entry : ((Map<Object, Object>) value).entrySet()) {
            counts.put(requiredString(entry.getKey(), message), requiredIntValue(entry.getValue(), message));
        }
        return counts;
    }

    /**
     * 从任务导入结果 JSON 中提取本批新建记录，支持 createdRecords 和 objectResults.createdIds 两种结构。
     */
    @SuppressWarnings("unchecked")
    private List<ImportedRecord> importedRecords(TenantImportJob job) {
        Map<String, Object> root = jsonMap(job.getImportResultJson());
        List<ImportedRecord> records = new ArrayList<>();
        addCreatedRecords(records, root.get("createdRecords"));
        addCreatedIdsFromObjectResults(records, root.get("objectResults"));
        Object nestedSummary = root.get("summary");
        if (nestedSummary instanceof Map) {
            Map<String, Object> summary = (Map<String, Object>) nestedSummary;
            addCreatedRecords(records, summary.get("createdRecords"));
            addCreatedIdsFromObjectResults(records, summary.get("objectResults"));
        }
        Map<String, ImportedRecord> uniqueRecords = new LinkedHashMap<>();
        for (ImportedRecord record : records) {
            // 正式导入摘要会在根级和 summary 同时保存 createdRecords，回滚前必须按类型和编号去重。
            uniqueRecords.put(record.objectType + "#" + record.objectId, record);
        }
        return new ArrayList<>(uniqueRecords.values());
    }

    /**
     * 解析 createdRecords 列表中的对象类型和对象编号。
     */
    @SuppressWarnings("unchecked")
    private void addCreatedRecords(List<ImportedRecord> records, Object value) {
        if (!(value instanceof List)) {
            return;
        }
        for (Object item : (List<Object>) value) {
            if (!(item instanceof Map)) {
                continue;
            }
            Map<String, Object> row = (Map<String, Object>) item;
            String objectType = normalizeObjectType(row.get("objectType"));
            Long objectId = optionalLong(row.get("objectId"));
            if (objectId != null) {
                records.add(new ImportedRecord(objectType, objectId));
            }
        }
    }

    /**
     * 解析 objectResults 中的 createdIds，便于批量编排导入结果被回滚服务读取。
     */
    @SuppressWarnings("unchecked")
    private void addCreatedIdsFromObjectResults(List<ImportedRecord> records, Object value) {
        if (!(value instanceof List)) {
            return;
        }
        for (Object item : (List<Object>) value) {
            if (!(item instanceof Map)) {
                continue;
            }
            Map<String, Object> objectResult = (Map<String, Object>) item;
            String objectType = normalizeObjectType(objectResult.get("objectType"));
            Object idsValue = objectResult.get("createdIds");
            if (!(idsValue instanceof List)) {
                continue;
            }
            for (Object idValue : (List<Object>) idsValue) {
                Long objectId = optionalLong(idValue);
                if (objectId != null) {
                    records.add(new ImportedRecord(objectType, objectId));
                }
            }
        }
    }

    /**
     * 判断记录是否被后续业务引用；被引用对象只返回阻止原因，不执行删除。
     */
    private String nonRollbackReason(Long tenantId, ImportedRecord record,
                                     Map<String, Set<Long>> batchObjectIds) {
        if ("customer".equals(record.objectType)) {
            if (hasExternalContacts(requireContactMapper().selectList(new QueryWrapper<Contact>()
                    .eq("tenant_id", tenantId).eq("customer_id", record.objectId)), batchObjectIds)) {
                return "客户已有联系人引用，不能直接回滚";
            }
            if (hasExternalOpportunities(requireOpportunityMapper().selectList(new QueryWrapper<Opportunity>()
                    .eq("tenant_id", tenantId).eq("customer_id", record.objectId)), batchObjectIds)) {
                return "客户已有商机引用，不能直接回滚";
            }
            if (hasExternalContracts(requireContractMapper().selectList(new QueryWrapper<Contract>()
                    .eq("tenant_id", tenantId).eq("customer_id", record.objectId)), batchObjectIds)) {
                return "客户已有合同引用，不能直接回滚";
            }
            if (hasExternalTickets(requireTicketMapper().selectList(new QueryWrapper<Ticket>()
                    .eq("tenant_id", tenantId).eq("customer_id", record.objectId)), batchObjectIds)) {
                return "客户已有工单引用，不能直接回滚";
            }
            if (hasExternalVisits(requireVisitPlanMapper().selectList(new QueryWrapper<VisitPlan>()
                    .eq("tenant_id", tenantId).eq("customer_id", record.objectId)), batchObjectIds)) {
                return "客户已有拜访引用，不能直接回滚";
            }
            if (hasExternalFollowTasks(requireFollowTaskMapper().selectList(new QueryWrapper<FollowTask>()
                    .eq("tenant_id", tenantId).eq("source_type", "customer").eq("source_id", record.objectId)),
                    batchObjectIds)) {
                return "客户已有跟进记录引用，不能直接回滚";
            }
        }
        if ("contact".equals(record.objectType)) {
            if (hasExternalVisits(requireVisitPlanMapper().selectList(new QueryWrapper<VisitPlan>()
                    .eq("tenant_id", tenantId).eq("contact_id", record.objectId)), batchObjectIds)) {
                return "联系人已有拜访引用，不能直接回滚";
            }
        }
        if ("opportunity".equals(record.objectType)
                && hasExternalContracts(requireContractMapper().selectList(new QueryWrapper<Contract>()
                .eq("tenant_id", tenantId).eq("opportunity_id", record.objectId)), batchObjectIds)) {
            return "商机已有合同引用，不能直接回滚";
        }
        return null;
    }

    /**
     * 建立本批对象类型到编号集合的索引，用于区分批内依赖和导入后新增外部引用。
     */
    private Map<String, Set<Long>> batchObjectIds(List<ImportedRecord> records) {
        Map<String, Set<Long>> result = new LinkedHashMap<>();
        for (ImportedRecord record : records) {
            if (!result.containsKey(record.objectType)) {
                result.put(record.objectType, new HashSet<Long>());
            }
            result.get(record.objectType).add(record.objectId);
        }
        return result;
    }

    /**
     * 判断编号是否属于本批指定对象类型。
     */
    private boolean isBatchObject(Map<String, Set<Long>> batchObjectIds, String objectType, Long objectId) {
        Set<Long> ids = batchObjectIds.get(objectType);
        return ids != null && ids.contains(objectId);
    }

    /**
     * 判断联系人结果中是否存在本批之外的新引用。
     */
    private boolean hasExternalContacts(List<Contact> rows, Map<String, Set<Long>> batchObjectIds) {
        if (rows == null) {
            return false;
        }
        for (Contact row : rows) {
            if (row != null && !isBatchObject(batchObjectIds, "contact", row.getId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断商机结果中是否存在本批之外的新引用。
     */
    private boolean hasExternalOpportunities(List<Opportunity> rows, Map<String, Set<Long>> batchObjectIds) {
        if (rows == null) {
            return false;
        }
        for (Opportunity row : rows) {
            if (row != null && !isBatchObject(batchObjectIds, "opportunity", row.getId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断合同结果中是否存在本批之外的新引用。
     */
    private boolean hasExternalContracts(List<Contract> rows, Map<String, Set<Long>> batchObjectIds) {
        if (rows == null) {
            return false;
        }
        for (Contract row : rows) {
            if (row != null && !isBatchObject(batchObjectIds, "contract", row.getId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断工单结果中是否存在本批之外的新引用。
     */
    private boolean hasExternalTickets(List<Ticket> rows, Map<String, Set<Long>> batchObjectIds) {
        if (rows == null) {
            return false;
        }
        for (Ticket row : rows) {
            if (row != null && !isBatchObject(batchObjectIds, "ticket", row.getId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断拜访结果中是否存在本批之外的新引用。
     */
    private boolean hasExternalVisits(List<VisitPlan> rows, Map<String, Set<Long>> batchObjectIds) {
        if (rows == null) {
            return false;
        }
        for (VisitPlan row : rows) {
            if (row != null && !isBatchObject(batchObjectIds, "visit", row.getId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断跟进任务结果中是否存在本批之外的新引用。
     */
    private boolean hasExternalFollowTasks(List<FollowTask> rows, Map<String, Set<Long>> batchObjectIds) {
        if (rows == null) {
            return false;
        }
        for (FollowTask row : rows) {
            if (row != null && !isBatchObject(batchObjectIds, "follow_record", row.getId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 删除单条可回滚记录，所有删除条件都带租户和对象编号，并返回命中行数供事务守卫。
     */
    private int deleteRecord(Long tenantId, ImportedRecord record) {
        if ("customer".equals(record.objectType)) {
            return requireCustomerMapper().delete(new QueryWrapper<Customer>().eq("tenant_id", tenantId).eq("id", record.objectId));
        }
        if ("contact".equals(record.objectType)) {
            return requireContactMapper().delete(new QueryWrapper<Contact>().eq("tenant_id", tenantId).eq("id", record.objectId));
        }
        if ("lead".equals(record.objectType)) {
            return requireLeadMapper().delete(new QueryWrapper<Lead>().eq("tenant_id", tenantId).eq("id", record.objectId));
        }
        if ("opportunity".equals(record.objectType)) {
            return requireOpportunityMapper().delete(new QueryWrapper<Opportunity>().eq("tenant_id", tenantId).eq("id", record.objectId));
        }
        if ("contract".equals(record.objectType)) {
            return requireContractMapper().delete(new QueryWrapper<Contract>().eq("tenant_id", tenantId).eq("id", record.objectId));
        }
        if ("ticket".equals(record.objectType)) {
            return requireTicketMapper().delete(new QueryWrapper<Ticket>().eq("tenant_id", tenantId).eq("id", record.objectId));
        }
        if ("visit".equals(record.objectType)) {
            return requireVisitPlanMapper().delete(new QueryWrapper<VisitPlan>().eq("tenant_id", tenantId).eq("id", record.objectId));
        }
        if ("follow_record".equals(record.objectType)) {
            return requireFollowTaskMapper().delete(new QueryWrapper<FollowTask>().eq("tenant_id", tenantId).eq("id", record.objectId));
        }
        throw new IllegalArgumentException("回滚对象类型无效");
    }

    /**
     * 同步当前任务下所有批次的回滚状态。
     */
    private void syncBatches(Long tenantId, Long jobId, String resultJson) {
        List<TenantImportBatch> batches = requireBatchMapper().selectList(new QueryWrapper<TenantImportBatch>()
                .eq("tenant_id", tenantId).eq("job_id", jobId));
        if (batches == null) {
            return;
        }
        for (TenantImportBatch batch : batches) {
            if (batch != null && tenantId.equals(batch.getTenantId()) && jobId.equals(batch.getJobId())) {
                batch.markImportResult(TenantImportJobService.STATUS_ROLLED_BACK, resultJson);
                requireBatchMapper().updateById(batch);
            }
        }
    }

    /**
     * 同步当前任务下所有批次的派生状态，不覆盖原始导入结果摘要。
     */
    private void syncBatchesStatus(Long tenantId, Long jobId, String status) {
        List<TenantImportBatch> batches = requireBatchMapper().selectList(new QueryWrapper<TenantImportBatch>()
                .eq("tenant_id", tenantId).eq("job_id", jobId));
        if (batches == null) {
            return;
        }
        for (TenantImportBatch batch : batches) {
            if (batch != null && tenantId.equals(batch.getTenantId()) && jobId.equals(batch.getJobId())) {
                batch.markStatus(status);
                requireBatchMapper().updateById(batch);
            }
        }
    }

    /**
     * 读取当前租户导入任务。
     */
    private TenantImportJob loadJob(Long tenantId, Long jobId) {
        TenantImportJob job = requireJobMapper().selectOne(new QueryWrapper<TenantImportJob>()
                .eq("tenant_id", tenantId).eq("id", jobId));
        if (job == null || !tenantId.equals(job.getTenantId())) {
            throw new IllegalArgumentException("导入任务不存在");
        }
        return job;
    }

    /**
     * 校验导入任务状态允许回滚，已回滚或尚未成功导入的任务不能重复撤销。
     */
    private void ensureRollbackableJob(TenantImportJob job) {
        String status = job.getStatus();
        if (TenantImportStatus.isRollbackSource(status)) {
            return;
        }
        throw new IllegalArgumentException("导入任务当前状态不可回滚");
    }

    /**
     * 将 JSON 字符串解析为 Map，空摘要按空 Map 处理。
     */
    private Map<String, Object> jsonMap(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new LinkedHashMap<>();
        }
        try {
            return JSON_MAPPER.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception ex) {
            throw new IllegalArgumentException("导入结果摘要格式无效");
        }
    }

    /**
     * 序列化回滚结果摘要。
     */
    private String toJson(Map<String, Object> result) {
        try {
            return JSON_MAPPER.writeValueAsString(result);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("回滚结果摘要序列化失败");
        }
    }

    /**
     * 判断查询结果是否有数据。
     */
    private boolean hasRows(List<?> rows) {
        return rows != null && !rows.isEmpty();
    }

    /**
     * 规范化回滚对象类型。
     */
    private String normalizeObjectType(Object value) {
        String objectType = requiredString(value, "回滚对象类型不能为空").toLowerCase(Locale.ROOT);
        if ("follow".equals(objectType) || "follow_task".equals(objectType)) {
            objectType = "follow_record";
        }
        if (!ROLLBACK_OBJECT_TYPES.contains(objectType)) {
            throw new IllegalArgumentException("回滚对象类型无效");
        }
        return objectType;
    }

    /**
     * 读取必填字符串。
     */
    private String requiredString(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选 Long。
     */
    private Long optionalLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return value instanceof Number ? ((Number) value).longValue() : Long.valueOf(String.valueOf(value).trim());
    }

    /**
     * 校验正整数参数。
     */
    private void requirePositive(Long value, String message) {
        if (value == null || value <= 0L) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 构造接口返回 Map。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            row.put(String.valueOf(values[i]), values[i + 1]);
        }
        return row;
    }

    /**
     * 获取导入任务 Mapper。
     */
    private TenantImportJobMapper requireJobMapper() {
        TenantImportJobMapper mapper = jobMapperProvider == null ? null : jobMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("导入任务组件不可用");
        }
        return mapper;
    }

    /**
     * 获取导入批次 Mapper。
     */
    private TenantImportBatchMapper requireBatchMapper() {
        TenantImportBatchMapper mapper = batchMapperProvider == null ? null : batchMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("导入批次组件不可用");
        }
        return mapper;
    }

    /**
     * 获取客户 Mapper。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    /**
     * 获取联系人 Mapper。
     */
    private ContactMapper requireContactMapper() {
        ContactMapper mapper = contactMapperProvider == null ? null : contactMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("联系人组件不可用");
        }
        return mapper;
    }

    /**
     * 获取线索 Mapper。
     */
    private LeadMapper requireLeadMapper() {
        LeadMapper mapper = leadMapperProvider == null ? null : leadMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("线索组件不可用");
        }
        return mapper;
    }

    /**
     * 获取商机 Mapper。
     */
    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机组件不可用");
        }
        return mapper;
    }

    /**
     * 获取合同 Mapper。
     */
    private ContractMapper requireContractMapper() {
        ContractMapper mapper = contractMapperProvider == null ? null : contractMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("合同组件不可用");
        }
        return mapper;
    }

    /**
     * 获取工单 Mapper。
     */
    private TicketMapper requireTicketMapper() {
        TicketMapper mapper = ticketMapperProvider == null ? null : ticketMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("工单组件不可用");
        }
        return mapper;
    }

    /**
     * 获取拜访 Mapper。
     */
    private VisitPlanMapper requireVisitPlanMapper() {
        VisitPlanMapper mapper = visitPlanMapperProvider == null ? null : visitPlanMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("拜访组件不可用");
        }
        return mapper;
    }

    /**
     * 获取跟进任务 Mapper。
     */
    private FollowTaskMapper requireFollowTaskMapper() {
        FollowTaskMapper mapper = followTaskMapperProvider == null ? null : followTaskMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("跟进任务组件不可用");
        }
        return mapper;
    }

    /**
     * 获取导入审计服务。
     */
    private TenantImportAuditService requireImportAuditService() {
        TenantImportAuditService service = importAuditServiceProvider == null
                ? null : importAuditServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("导入审计组件不可用");
        }
        return service;
    }

    /**
     * 调用导入动作权限服务，回滚预览也必须由后端校验导入管理权限。
     */
    private void requireAction(Long tenantId, Long actorUserId, String roleCode, String actionCode, Long jobId) {
        TenantActionPermissionService service = actionPermissionServiceProvider == null
                ? null : actionPermissionServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("导入权限组件不可用");
        }
        service.requireAction(tenantId, actorUserId, roleCode, actionCode, "import_job", jobId);
    }

    /**
     * 已导入新建记录。
     */
    private static class ImportedRecord {
        private final String objectType;
        private final Long objectId;

        /**
         * 创建已导入记录。
         */
        private ImportedRecord(String objectType, Long objectId) {
            this.objectType = objectType;
            this.objectId = objectId;
        }
    }

    /**
     * 回滚计划，区分可回滚和被引用阻止的记录。
     */
    private static class RollbackPlan {
        private final List<ImportedRecord> rollbackableRecords = new ArrayList<>();
        private final List<ImportedRecord> blockedRecords = new ArrayList<>();
        private final List<Map<String, Object>> nonRollbackReasons = new ArrayList<>();
        private final Map<String, Integer> objectCounts = new LinkedHashMap<>();

        /**
         * 统计对象类型数量。
         */
        private void incrementObjectCount(String objectType) {
            objectCounts.put(objectType, objectCounts.getOrDefault(objectType, 0) + 1);
        }

        /**
         * 返回本批涉及记录总数。
         */
        private int totalCount() {
            return rollbackableRecords.size() + blockedRecords.size();
        }
    }
}
