package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadFollowRecordMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadFollowRecord;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户线索跟进服务，负责线索跟进记录查询、创建以及由跟进动作派生的线索待办。
 */
@Service
public class TenantLeadFollowService {
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private LeadFollowRecordMapper leadFollowRecordMapper;
    private FollowTaskMapper followTaskMapper;
    private TenantActivitySyncService tenantActivitySyncService;

    /**
     * 注入线索跟进业务所需的基础 Mapper Provider，便于旧门面手动构造时保持兼容。
     */
    public TenantLeadFollowService(ObjectProvider<LeadMapper> leadMapperProvider,
                                   ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.leadMapperProvider = leadMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 注入线索跟进记录 Mapper，跟进记录读写必须真实落库。
     */
    @Autowired(required = false)
    public void setLeadFollowRecordMapper(LeadFollowRecordMapper leadFollowRecordMapper) {
        this.leadFollowRecordMapper = leadFollowRecordMapper;
    }

    /**
     * 注入跟进任务 Mapper，用于跟进记录设置下次跟进时间时创建或改期待办。
     */
    @Autowired(required = false)
    public void setFollowTaskMapper(FollowTaskMapper followTaskMapper) {
        this.followTaskMapper = followTaskMapper;
    }

    /**
     * 注入统一活动同步服务，线索跟进和派生待办写入后进入活动时间线。
     */
    @Autowired(required = false)
    public void setTenantActivitySyncService(TenantActivitySyncService tenantActivitySyncService) {
        this.tenantActivitySyncService = tenantActivitySyncService;
    }

    /**
     * 查询当前租户线索跟进记录，先校验线索归属，再按租户和线索联合读取记录。
     */
    public List<Map<String, Object>> tenantLeadFollowRecords(Long tenantId, Long leadId) {
        return tenantLeadFollowRecords(tenantId, leadId, null, null);
    }

    /**
     * 查询当前租户线索跟进记录，普通成员只能读取本人负责线索下的跟进历史。
     */
    public List<Map<String, Object>> tenantLeadFollowRecords(Long tenantId, Long leadId,
                                                             Long currentUserId, String roleCode) {
        LeadMapper leadMapper = requireLeadMapper();
        loadTenantLeadForRead(leadMapper, tenantId, leadId, currentUserId, roleCode);
        List<LeadFollowRecord> records = requireLeadFollowRecordMapper().selectList(tenantScope(tenantId)
                .leadFollowRecordQuery(leadId)
                .orderByDesc("followed_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (LeadFollowRecord record : records) {
            rows.add(leadFollowRecordRow(record));
        }
        return rows;
    }

    /**
     * 新增当前租户线索跟进记录，忽略前端伪造的租户、线索和操作者字段。
     */
    public Map<String, Object> createTenantLeadFollowRecord(Long tenantId, Long actorUserId,
                                                            Long leadId, Map<String, Object> body) {
        LeadMapper leadMapper = requireLeadMapper();
        Lead lead = loadTenantLeadForUpdate(leadMapper, tenantId, leadId);
        String followType = normalizeLeadFollowType(body.get("followType"));
        String content = stringValue(body.get("content"), "跟进内容不能为空");
        LeadFollowRecord record = new LeadFollowRecord(null, tenantId, leadId, actorUserId, followType, content);
        requireLeadFollowRecordMapper().insert(record);
        syncLeadFollowRecord(lead, record);
        FollowTask followTask = createLeadFollowTaskIfNeeded(lead, actorUserId, body);
        syncFollowTask(followTask, actorUserId);
        writeTenantAuditLog(tenantId, actorUserId, "lead.follow_record_created",
                "线索 " + leadId + " 新增跟进记录，类型=" + followType);
        return leadFollowRecordRow(record);
    }

    /**
     * 线索跟进可同步生成下一次沟通待办，任务负责人继承线索负责人，未分配线索回落为当前跟进人。
     */
    private FollowTask createLeadFollowTaskIfNeeded(Lead lead, Long actorUserId, Map<String, Object> body) {
        LocalDateTime nextFollowAt = optionalLocalDateTime(body.get("nextFollowAt"), "下次跟进时间格式无效");
        if (nextFollowAt == null) {
            return null;
        }
        FollowTask pendingTask = pendingLeadFollowTask(lead);
        if (pendingTask != null) {
            pendingTask.reschedule(nextFollowAt, LocalDateTime.now());
            updateTenantFollowTaskWithinTenant(requireFollowTaskMapper(), lead.getTenantId(), pendingTask);
            writeTenantAuditLog(lead.getTenantId(), actorUserId, "follow_task.rescheduled",
                    "线索 " + lead.getId() + " 跟进记录改期未完成任务 " + pendingTask.getId()
                            + "，触发来源=lead.follow_record");
            return pendingTask;
        }
        Long ownerUserId = lead.getOwnerUserId() == null ? actorUserId : lead.getOwnerUserId();
        if (ownerUserId == null) {
            return null;
        }
        FollowTask task = new FollowTask(null, lead.getTenantId(), ownerUserId,
                "lead", lead.getId(), "跟进线索：" + lead.getName(),
                "线索跟进记录设置的下次沟通时间", nextFollowAt);
        requireFollowTaskMapper().insert(task);
        return task;
    }

    /**
     * 查找同一线索当前仍未完成的自动任务，并对结果做字段防御校验，避免重复生成待办。
     */
    private FollowTask pendingLeadFollowTask(Lead lead) {
        List<FollowTask> tasks = requireFollowTaskMapper().selectList(tenantScope(lead.getTenantId()).followTaskQuery()
                .eq("source_type", "lead")
                .eq("source_id", lead.getId())
                .eq("status", "pending"));
        for (FollowTask task : tasks) {
            if (isCurrentPendingLeadTask(task, lead.getTenantId(), lead.getId())) {
                return task;
            }
        }
        return null;
    }

    /**
     * 对 Mapper 返回结果再做业务字段防御校验，避免异常桩或脏数据导致改期其他租户、其他来源或历史任务。
     */
    private boolean isCurrentPendingLeadTask(FollowTask task, Long tenantId, Long leadId) {
        return task != null
                && tenantId.equals(task.getTenantId())
                && "lead".equals(task.getSourceType())
                && leadId.equals(task.getSourceId())
                && "pending".equals(task.getStatus());
    }

    /**
     * 按当前租户和线索编号读取线索，确保租户后台不能修改其他企业销售数据。
     */
    private Lead loadTenantLeadForUpdate(LeadMapper leadMapper, Long tenantId, Long leadId) {
        Lead lead = leadMapper.selectOne(tenantScope(tenantId).leadQuery()
                .eq("id", leadId));
        if (lead == null) {
            throw new IllegalArgumentException("线索不存在或不属于当前企业");
        }
        return lead;
    }

    /**
     * 按最小 CRM 数据权限读取线索，普通成员必须同时命中本人负责人条件。
     */
    private Lead loadTenantLeadForRead(LeadMapper leadMapper, Long tenantId, Long leadId,
                                       Long currentUserId, String roleCode) {
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        QueryWrapper<Lead> query = tenantScope(tenantId).leadQuery().eq("id", leadId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        Lead lead = leadMapper.selectOne(query);
        if (lead == null) {
            throw new IllegalArgumentException("线索不存在或不属于当前企业");
        }
        ensureCrmOwnerReadable(lead.getOwnerUserId(), currentUserId, roleCode);
        return lead;
    }

    /**
     * 计算 CRM 读取负责人范围：owner/admin 可使用请求筛选，其他租户角色只能使用当前登录用户编号。
     */
    private Long effectiveCrmOwnerScope(Long currentUserId, String roleCode, Long requestedOwnerUserId) {
        if (canReadAllCrm(roleCode)) {
            return requestedOwnerUserId;
        }
        return currentUserId;
    }

    /**
     * 判断当前租户角色是否拥有 CRM 全量读取范围，现阶段仅开放给 owner 和 admin。
     */
    private boolean canReadAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode);
    }

    /**
     * 对已加载实体再做负责人校验，避免异常 Mapper 或测试桩返回了不符合查询条件的数据。
     */
    private void ensureCrmOwnerReadable(Long ownerUserId, Long currentUserId, String roleCode) {
        if (canReadAllCrm(roleCode)) {
            return;
        }
        if (currentUserId == null || ownerUserId == null || !currentUserId.equals(ownerUserId)) {
            throw new IllegalStateException("无权读取该 CRM 数据");
        }
    }

    /**
     * 将线索跟进记录转换为租户 CRM 展示字段，保留跟进人用于后续审计和协作查看。
     */
    private Map<String, Object> leadFollowRecordRow(LeadFollowRecord record) {
        return row(
                "id", record.getId(),
                "tenantId", record.getTenantId(),
                "leadId", record.getLeadId(),
                "actorUserId", record.getActorUserId(),
                "followType", record.getFollowType(),
                "content", record.getContent(),
                "followedAt", record.getFollowedAt()
        );
    }

    /**
     * 按当前租户和跟进任务编号执行任务更新，避免状态变更最终退化为只按主键更新。
     */
    private void updateTenantFollowTaskWithinTenant(FollowTaskMapper mapper, Long tenantId, FollowTask task) {
        mapper.update(task, tenantScope(tenantId).followTaskQuery().eq("id", task.getId()));
    }

    /**
     * 同步线索跟进活动，组件缺失时不影响原线索跟进主流程。
     */
    private void syncLeadFollowRecord(Lead lead, LeadFollowRecord record) {
        if (tenantActivitySyncService != null) {
            tenantActivitySyncService.syncLeadFollowRecord(lead, record);
        }
    }

    /**
     * 同步线索派生待办活动，未生成任务时无需写活动。
     */
    private void syncFollowTask(FollowTask task, Long actorUserId) {
        if (tenantActivitySyncService != null && task != null) {
            tenantActivitySyncService.syncFollowTask(task, actorUserId);
        }
    }

    /**
     * 获取线索 Mapper，跟进记录入口必须先校验线索归属。
     */
    private LeadMapper requireLeadMapper() {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper == null) {
            throw new IllegalStateException("线索查询组件不可用");
        }
        return leadMapper;
    }

    /**
     * 获取线索跟进记录 Mapper，跟进记录必须真实落库，不再回落演示数据。
     */
    private LeadFollowRecordMapper requireLeadFollowRecordMapper() {
        if (leadFollowRecordMapper == null) {
            throw new IllegalStateException("线索跟进记录组件不可用");
        }
        return leadFollowRecordMapper;
    }

    /**
     * 获取跟进任务 Mapper，跟进记录设置下次跟进时必须真实创建或改期待办。
     */
    private FollowTaskMapper requireFollowTaskMapper() {
        if (followTaskMapper == null) {
            throw new IllegalStateException("跟进任务组件不可用");
        }
        return followTaskMapper;
    }

    /**
     * 写入租户侧关键动作审计日志，Mapper 缺失时保持静默兼容无数据库测试场景。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 规范化线索跟进类型，只允许写入系统可识别的沟通方式，避免列表筛选和统计口径失真。
     */
    private String normalizeLeadFollowType(Object value) {
        String followType = optionalString(value);
        if (followType == null) {
            return "note";
        }
        if ("note".equals(followType) || "phone".equals(followType)
                || "wechat".equals(followType) || "meeting".equals(followType)) {
            return followType;
        }
        throw new IllegalArgumentException("跟进类型只能是 note、phone、wechat 或 meeting");
    }

    /**
     * 读取必填文本参数，统一处理空白值并返回稳定业务错误。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null，便于数据库表达未填写。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选日期时间，下次跟进时间用于今日待办和逾期统计。
     */
    private LocalDateTime optionalLocalDateTime(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            if (text.length() == 10) {
                return LocalDate.parse(text).atStartOfDay();
            }
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 创建当前租户的查询工厂，CRM 读写入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 按顺序构造接口返回行，保持旧控制台接口字段顺序稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
