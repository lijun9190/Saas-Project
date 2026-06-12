package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CampaignMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadFollowRecordMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Campaign;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadFollowRecord;
import com.aicode.saas.common.ConcurrentModificationException;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户线索命令服务，负责当前租户线索创建、编辑和删除等会改变线索状态的业务动作。
 */
@Service
public class TenantLeadCommandService {
    private static final Logger log = LoggerFactory.getLogger(TenantLeadCommandService.class);
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider;
    private LeadFollowRecordMapper leadFollowRecordMapper;
    private FollowTaskMapper followTaskMapper;
    private CampaignMapper campaignMapper;
    private TenantAutomationExecutionService automationExecutionService;
    private TenantFieldRuleService tenantFieldRuleService;

    /**
     * 注入线索命令所需 Mapper 和套餐权益服务，写操作在 Mapper 不可用时按入口语义降级或报错。
     */
    public TenantLeadCommandService(ObjectProvider<LeadMapper> leadMapperProvider,
                                    ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                    ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider) {
        this.leadMapperProvider = leadMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.planEntitlementServiceProvider = planEntitlementServiceProvider;
    }

    /**
     * 注入线索跟进记录 Mapper，用于命令结果补充最近跟进摘要。
     */
    @Autowired(required = false)
    public void setLeadFollowRecordMapper(LeadFollowRecordMapper leadFollowRecordMapper) {
        this.leadFollowRecordMapper = leadFollowRecordMapper;
    }

    /**
     * 注入跟进任务 Mapper，用于线索状态进入跟进中时自动创建后续待办。
     */
    @Autowired(required = false)
    public void setFollowTaskMapper(FollowTaskMapper followTaskMapper) {
        this.followTaskMapper = followTaskMapper;
    }

    /**
     * 注入 Campaign Mapper，用于线索关联活动时按当前租户校验活动可用性。
     */
    @Autowired(required = false)
    public void setCampaignMapper(CampaignMapper campaignMapper) {
        this.campaignMapper = campaignMapper;
    }

    /**
     * 注入自动化执行服务，线索创建成功后触发租户配置的新线索分配规则。
     */
    @Autowired(required = false)
    public void setAutomationExecutionService(TenantAutomationExecutionService automationExecutionService) {
        this.automationExecutionService = automationExecutionService;
    }

    /**
     * 注入字段规则服务，用于线索创建和编辑时执行租户表单必填校验。
     */
    @Autowired(required = false)
    public void setTenantFieldRuleService(TenantFieldRuleService tenantFieldRuleService) {
        this.tenantFieldRuleService = tenantFieldRuleService;
    }

    /**
     * 新增租户线索，租户与负责人都来自服务端登录态，写入前执行套餐线索容量校验。
     */
    public Map<String, Object> createTenantLead(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return createTenantLead(tenantId, actorUserId, null, body);
    }

    /**
     * 新增租户线索并携带角色上下文，服务端必填规则按对象、状态和角色执行。
     */
    public Map<String, Object> createTenantLead(Long tenantId, Long actorUserId, String roleCode, Map<String, Object> body) {
        String name = stringValue(body.get("name"), "线索名称不能为空");
        String source = stringValue(body.get("source"), "线索来源不能为空");
        String phone = normalizeLeadPhone(body.get("phone"));
        String email = normalizeLeadEmail(body.get("email"));
        String channel = optionalString(body.get("channel"));
        String campaign = optionalString(body.get("campaign"));
        String utmSource = optionalString(body.get("utmSource"));
        String utmMedium = optionalString(body.get("utmMedium"));
        String utmCampaign = optionalString(body.get("utmCampaign"));
        String utmContent = optionalString(body.get("utmContent"));
        String utmTerm = optionalString(body.get("utmTerm"));
        Campaign campaignObject = usableCampaignOrNull(tenantId, optionalLong(body.get("campaignId")));
        String campaignName = campaignObject == null ? campaign : campaignObject.getCampaignName();
        String nurtureStage = normalizeNurtureStage(body.get("nurtureStage"), "new");
        Integer leadScore = normalizeLeadScore(body.get("leadScore"), 0);
        LocalDateTime slaDeadlineAt = optionalDateTime(body.get("slaDeadlineAt"), "线索SLA截止时间格式必须是 yyyy-MM-ddTHH:mm:ss");
        LocalDateTime firstResponseAt = optionalDateTime(body.get("firstResponseAt"), "线索首次响应时间格式必须是 yyyy-MM-ddTHH:mm:ss");
        String invalidReason = optionalString(body.get("invalidReason"));
        validateFieldRules(tenantId, "new", roleCode, body);
        ensureLeadCapacity(tenantId, 1);
        Lead lead = new Lead(null, tenantId, name, source, actorUserId);
        lead.updateContactInfo(phone, email);
        lead.updateAttribution(channel, campaignName, utmSource, utmMedium, utmCampaign, utmContent, utmTerm);
        lead.updateCampaignNurture(campaignObject == null ? null : campaignObject.getId(), campaignName,
                nurtureStage, leadScore, slaDeadlineAt, firstResponseAt, invalidReason);
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper != null) {
            leadMapper.insert(lead);
        }
        executeLeadCreatedAutomation(tenantId, actorUserId, lead);
        return leadRow(lead);
    }

    /**
     * 在线索创建落库后触发自动化，组件缺失或线索编号未生成时不影响主流程。
     */
    private void executeLeadCreatedAutomation(Long tenantId, Long actorUserId, Lead lead) {
        if (automationExecutionService == null || lead.getId() == null) {
            return;
        }
        try {
            automationExecutionService.executeLeadCreated(tenantId, actorUserId, lead);
        } catch (RuntimeException ex) {
            // 线索已完成落库，自动化执行失败不能反向破坏主流程，详细失败由自动化执行日志负责承接。
            log.warn("线索创建后自动化执行失败，tenantId={}, leadId={}", tenantId, lead.getId());
        }
    }

    /**
     * 编辑当前租户线索基础信息，按租户与线索编号读取后再带租户条件更新。
     */
    public Map<String, Object> updateTenantLead(Long tenantId, Long actorUserId, Long leadId, Map<String, Object> body) {
        String name = stringValue(body.get("name"), "线索名称不能为空");
        String source = stringValue(body.get("source"), "线索来源不能为空");
        String phone = normalizeLeadPhone(body.get("phone"));
        String email = normalizeLeadEmail(body.get("email"));
        String status = normalizeEditableLeadStatus(body.get("status"));
        Long campaignId = optionalLong(body.get("campaignId"));
        String requestedCampaign = optionalString(body.get("campaign"));
        LocalDateTime slaDeadlineAt = optionalDateTime(body.get("slaDeadlineAt"), "线索SLA截止时间格式必须是 yyyy-MM-ddTHH:mm:ss");
        LocalDateTime firstResponseAt = optionalDateTime(body.get("firstResponseAt"), "线索首次响应时间格式必须是 yyyy-MM-ddTHH:mm:ss");
        String invalidReason = optionalString(body.get("invalidReason"));
        validateFieldRules(tenantId, status == null ? "new" : status, null, body);
        LeadMapper leadMapper = requireLeadMapper();
        Lead lead = loadTenantLeadForUpdate(leadMapper, tenantId, leadId);
        String oldStatus = lead.getStatus();
        lead.updateBasicInfo(name, source);
        lead.updateContactInfo(phone, email);
        Campaign campaignObject = usableCampaignOrNull(tenantId, campaignId);
        String campaignName = campaignObject == null ? requestedCampaign : campaignObject.getCampaignName();
        String nurtureStage = normalizeNurtureStage(body.get("nurtureStage"),
                lead.getNurtureStage() == null ? "new" : lead.getNurtureStage());
        Integer leadScore = normalizeLeadScore(body.get("leadScore"),
                lead.getLeadScore() == null ? 0 : lead.getLeadScore());
        LocalDateTime effectiveSlaDeadlineAt = body.containsKey("slaDeadlineAt") ? slaDeadlineAt : lead.getSlaDeadlineAt();
        LocalDateTime effectiveFirstResponseAt = body.containsKey("firstResponseAt") ? firstResponseAt : lead.getFirstResponseAt();
        String effectiveInvalidReason = body.containsKey("invalidReason") ? invalidReason : lead.getInvalidReason();
        lead.updateCampaignNurture(campaignObject == null ? campaignId : campaignObject.getId(), campaignName,
                nurtureStage, leadScore, effectiveSlaDeadlineAt, effectiveFirstResponseAt, effectiveInvalidReason);
        if (status != null && !status.equals(oldStatus)) {
            lead.changeStatus(status);
            createLeadStatusFollowTaskIfNeeded(lead, actorUserId, oldStatus, status);
        }
        updateTenantLeadWithinTenant(leadMapper, tenantId, lead);
        writeTenantAuditLog(tenantId, actorUserId, "lead.updated",
                "线索 " + leadId + " 更新为名称=" + name + "，来源=" + source);
        return leadRow(lead);
    }

    /**
     * 删除当前租户内未转化线索，避免破坏客户来源追溯链路。
     */
    public Map<String, Object> deleteTenantLead(Long tenantId, Long actorUserId, Long leadId) {
        LeadMapper leadMapper = requireLeadMapper();
        Lead lead = loadTenantLeadForUpdate(leadMapper, tenantId, leadId);
        if ("converted".equals(lead.getStatus())) {
            throw new IllegalStateException("已转化线索不允许删除");
        }
        deleteTenantLeadWithinTenant(leadMapper, tenantId, leadId);
        writeTenantAuditLog(tenantId, actorUserId, "lead.deleted", "线索 " + leadId + " 已删除");
        return row("leadId", leadId, "tenantId", tenantId, "deleted", true);
    }

    /**
     * 执行线索字段必填规则校验，规则服务未启用时保持旧写入路径兼容。
     */
    private void validateFieldRules(Long tenantId, String status, String roleCode, Map<String, Object> body) {
        if (tenantFieldRuleService != null) {
            tenantFieldRuleService.validateRequiredFields(tenantId, "lead", status, null, roleCode, body);
        }
    }

    /**
     * 线索从新线索进入跟进中时自动生成待办，已有待办则跳过，避免状态筛选和待办提醒脱节。
     */
    private void createLeadStatusFollowTaskIfNeeded(Lead lead, Long actorUserId, String oldStatus, String newStatus) {
        if (!"new".equals(oldStatus) || !"following".equals(newStatus)) {
            return;
        }
        if (pendingLeadFollowTask(lead) != null) {
            return;
        }
        Long ownerUserId = lead.getOwnerUserId() == null ? actorUserId : lead.getOwnerUserId();
        if (ownerUserId == null) {
            return;
        }
        FollowTask task = new FollowTask(null, lead.getTenantId(), ownerUserId,
                "lead", lead.getId(), "跟进线索：" + lead.getName(),
                "线索状态变为跟进中后自动生成待办", LocalDateTime.now().plusDays(1));
        requireFollowTaskMapper().insert(task);
        writeTenantAuditLog(lead.getTenantId(), actorUserId, "follow_task.created",
                "线索 " + lead.getId() + " 状态变为跟进中后自动生成待办，负责人=" + ownerUserId);
    }

    /**
     * 查找同一线索当前仍未完成的自动任务，供线索状态更新入口避免重复生成待办。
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
     * 对 Mapper 返回结果再做业务字段防御校验，避免异常桩或脏数据导致读取其他来源或历史任务。
     */
    private boolean isCurrentPendingLeadTask(FollowTask task, Long tenantId, Long leadId) {
        return task != null
                && tenantId.equals(task.getTenantId())
                && "lead".equals(task.getSourceType())
                && leadId.equals(task.getSourceId())
                && "pending".equals(task.getStatus());
    }

    /**
     * 将线索实体转换为租户 CRM 列表字段，保留负责人编号用于后续权限和分配展示。
     */
    private Map<String, Object> leadRow(Lead lead) {
        Map<String, Object> data = row(
                "id", lead.getId(),
                "tenantId", lead.getTenantId(),
                "name", lead.getName(),
                "company", lead.getCompany(),
                "source", lead.getSource(),
                "phone", lead.getPhone(),
                "email", lead.getEmail(),
                "remark", lead.getRemark(),
                "channel", lead.getChannel(),
                "campaign", lead.getCampaign(),
                "utmSource", lead.getUtmSource(),
                "utmMedium", lead.getUtmMedium(),
                "utmCampaign", lead.getUtmCampaign(),
                "utmContent", lead.getUtmContent(),
                "utmTerm", lead.getUtmTerm(),
                "campaignId", lead.getCampaignId(),
                "nurtureStage", lead.getNurtureStage(),
                "leadScore", lead.getLeadScore(),
                "slaDeadlineAt", lead.getSlaDeadlineAt(),
                "firstResponseAt", lead.getFirstResponseAt(),
                "invalidReason", lead.getInvalidReason(),
                "ownerUserId", lead.getOwnerUserId(),
                "status", lead.getStatus(),
                "convertedCustomerId", lead.getConvertedCustomerId(),
                "createdAt", lead.getCreatedAt(),
                "concurrencyVersion", lead.getConcurrencyVersion(),
                "unassigned", lead.getOwnerUserId() == null
        );
        data.putAll(leadFollowSummary(lead));
        return data;
    }

    /**
     * 汇总线索最近跟进情况，供销售按未跟进天数判断优先级。
     */
    private Map<String, Object> leadFollowSummary(Lead lead) {
        LocalDateTime lastFollowAt = null;
        if (leadFollowRecordMapper != null && lead.getId() != null) {
            List<LeadFollowRecord> records = leadFollowRecordMapper.selectList(tenantScope(lead.getTenantId())
                    .leadFollowRecordQuery(lead.getId())
                    .orderByDesc("followed_at"));
            if (records != null && !records.isEmpty()) {
                lastFollowAt = records.get(0).getFollowedAt();
            }
        }
        LocalDateTime baseline = lastFollowAt == null ? lead.getCreatedAt() : lastFollowAt;
        Long unfollowedDays = baseline == null ? null : ChronoUnit.DAYS.between(baseline.toLocalDate(), LocalDate.now());
        boolean overdue = unfollowedDays != null && unfollowedDays >= 3 && !"converted".equals(lead.getStatus());
        return row(
                "lastFollowAt", lastFollowAt,
                "unfollowedDays", unfollowedDays,
                "overdue", overdue
        );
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
     * 按当前租户和线索编号执行线索更新，避免前置读取之后又退化为只按主键写入。
     */
    private void updateTenantLeadWithinTenant(LeadMapper leadMapper, Long tenantId, Lead lead) {
        int updated = leadMapper.update(lead, new UpdateWrapper<Lead>()
                .eq("tenant_id", tenantId)
                .eq("id", lead.getId())
                .eq("concurrency_version", lead.getConcurrencyVersion())
                .setSql("concurrency_version = concurrency_version + 1"));
        if (updated != 1) {
            throw new ConcurrentModificationException("lead", lead.getId());
        }
    }

    /**
     * 按当前租户和线索编号执行线索删除，确保删除动作和读取动作使用同一个租户边界。
     */
    private void deleteTenantLeadWithinTenant(LeadMapper leadMapper, Long tenantId, Long leadId) {
        leadMapper.delete(tenantScope(tenantId).leadQuery().eq("id", leadId));
    }

    /**
     * 在线索新增前执行套餐线索容量校验，批量导入仍由导入入口自行按批次数量校验。
     */
    private void ensureLeadCapacity(Long tenantId, int requestedCount) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.ensureLeadCapacity(tenantId, requestedCount);
        }
    }

    /**
     * 获取线索 Mapper，线索更新和删除必须真实读取和写入线索表。
     */
    private LeadMapper requireLeadMapper() {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper == null) {
            throw new IllegalStateException("线索查询组件不可用");
        }
        return leadMapper;
    }

    /**
     * 获取跟进任务 Mapper，状态进入跟进中时必须真实创建待办。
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
     * 规范化线索手机号，统一去掉空白、横杠和括号，便于后续按联系方式稳定去重。
     */
    private String normalizeLeadPhone(Object value) {
        String phone = normalizeLeadPhoneForCompare(value);
        if (phone == null) {
            return null;
        }
        if (!phone.matches("^\\+?\\d{6,20}$")) {
            throw new IllegalArgumentException("线索电话格式不正确");
        }
        return phone;
    }

    /**
     * 按重复比较口径清洗手机号，历史脏数据只做分隔符归一，不在读取路径抛出异常。
     */
    private String normalizeLeadPhoneForCompare(Object value) {
        String phone = optionalString(value);
        if (phone == null) {
            return null;
        }
        String normalized = phone.replaceAll("[\\s\\-()]", "");
        return normalized.isEmpty() ? null : normalized;
    }

    /**
     * 规范化线索邮箱，统一小写并做基础格式校验，避免同一邮箱因大小写被拆成多条线索。
     */
    private String normalizeLeadEmail(Object value) {
        String email = normalizeLeadEmailForCompare(value);
        if (email == null) {
            return null;
        }
        if (!email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            throw new IllegalArgumentException("线索邮箱格式不正确");
        }
        return email;
    }

    /**
     * 按重复比较口径清洗邮箱，读取历史数据时只做小写归一，避免脏数据影响整个列表。
     */
    private String normalizeLeadEmailForCompare(Object value) {
        String email = optionalString(value);
        return email == null ? null : email.toLowerCase();
    }

    /**
     * 规范化线索编辑状态，转客户必须走独立接口，避免普通编辑绕过联系人沉淀、任务关闭和审计流程。
     */
    private String normalizeEditableLeadStatus(Object value) {
        String status = optionalString(value);
        if (status == null) {
            return null;
        }
        if ("new".equals(status) || "following".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("线索编辑状态只能是 new 或 following，转客户请使用转化接口");
    }

    /**
     * 校验线索培育阶段白名单，普通编辑不得写入转客户等跨流程状态。
     */
    private String normalizeNurtureStage(Object value, String defaultValue) {
        String stage = optionalString(value);
        if (stage == null) {
            return defaultValue;
        }
        if ("new".equals(stage) || "nurturing".equals(stage) || "qualified".equals(stage) || "invalid".equals(stage)) {
            return stage;
        }
        throw new IllegalArgumentException("线索培育阶段只能是 new、nurturing、qualified 或 invalid");
    }

    /**
     * 校验线索评分范围，评分用于站内优先级排序，不接受异常负数或超过百分制的值。
     */
    private Integer normalizeLeadScore(Object value, Integer defaultValue) {
        Long parsed = optionalLong(value);
        if (parsed == null) {
            return defaultValue;
        }
        if (parsed < 0 || parsed > 100) {
            throw new IllegalArgumentException("线索评分必须在 0 到 100 之间");
        }
        return parsed.intValue();
    }

    /**
     * 按当前租户读取可用 Campaign，线索只能关联启用活动，避免跨租户或停用活动被前端强行写入。
     */
    private Campaign usableCampaignOrNull(Long tenantId, Long campaignId) {
        if (campaignId == null) {
            return null;
        }
        CampaignMapper mapper = requireCampaignMapper();
        Campaign campaign = mapper.selectOne(new QueryWrapper<Campaign>()
                .eq("tenant_id", tenantId)
                .eq("id", campaignId)
                .eq("status", "active"));
        if (campaign == null || !tenantId.equals(campaign.getTenantId()) || !"active".equals(campaign.getStatus())) {
            throw new IllegalArgumentException("Campaign 不存在或不可用于当前企业线索");
        }
        return campaign;
    }

    /**
     * 获取 Campaign Mapper，线索提交 campaignId 时必须真实校验活动归属和状态。
     */
    private CampaignMapper requireCampaignMapper() {
        if (campaignMapper == null) {
            throw new IllegalStateException("Campaign 组件不可用");
        }
        return campaignMapper;
    }

    /**
     * 读取可选时间，入参为空时返回空，格式错误时返回稳定业务提示。
     */
    private LocalDateTime optionalDateTime(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取可选长整数，空白值返回空，供 Campaign 编号和评分等结构化字段复用。
     */
    private Long optionalLong(Object value) {
        String text = optionalString(value);
        return text == null ? null : Long.valueOf(text);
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
