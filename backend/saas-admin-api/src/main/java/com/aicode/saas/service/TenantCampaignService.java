package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CampaignMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Campaign;
import com.aicode.saas.module.crm.model.Lead;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户 Campaign 服务，负责站内营销活动的查询、创建、编辑和启停等租户内业务动作。
 */
@Service
public class TenantCampaignService {
    private final ObjectProvider<CampaignMapper> campaignMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private LeadMapper leadMapper;

    /**
     * 注入 Campaign 持久化和审计依赖，所有写入都由服务端登录态租户兜底。
     */
    public TenantCampaignService(ObjectProvider<CampaignMapper> campaignMapperProvider,
                                 ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.campaignMapperProvider = campaignMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 注入线索 Mapper，用于 Campaign 详情按服务端租户范围汇总关联线索和转化结果。
     */
    @Autowired(required = false)
    public void setLeadMapper(LeadMapper leadMapper) {
        this.leadMapper = leadMapper;
    }

    /**
     * 查询当前用户可见 Campaign，普通成员只能读取本人负责活动，管理员可按负责人筛选。
     */
    public List<Map<String, Object>> campaigns(Long tenantId, Long currentUserId, String roleCode, String keyword,
                                               String status, Long ownerUserId, String source, String channel,
                                               String startAt, String endAt) {
        QueryWrapper<Campaign> query = campaignQuery(tenantId, currentUserId, roleCode, ownerUserId);
        applyTextFilters(query, keyword, status, source, channel);
        applyTimeWindowFilters(query, startAt, endAt);
        List<Campaign> campaigns = requireCampaignMapper().selectList(query.orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Campaign campaign : campaigns == null ? new ArrayList<Campaign>() : campaigns) {
            if (isCurrentTenant(campaign, tenantId) && canReadOwner(campaign, currentUserId, roleCode)) {
                rows.add(campaignRow(campaign));
            }
        }
        return rows;
    }

    /**
     * 查询 Campaign 下拉选项，只返回启用活动，供线索创建和导入映射选择使用。
     */
    public List<Map<String, Object>> campaignOptions(Long tenantId, Long currentUserId, String roleCode, String keyword) {
        List<Map<String, Object>> rows = campaigns(tenantId, currentUserId, roleCode, keyword,
                "active", null, null, null, null, null);
        List<Map<String, Object>> options = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            options.add(row("id", row.get("id"), "campaignCode", row.get("campaignCode"),
                    "campaignName", row.get("campaignName"), "source", row.get("source"),
                    "channel", row.get("channel")));
        }
        return options;
    }

    /**
     * 读取 Campaign 详情，先按租户和编号查询，再按负责人范围做二次防御。
     */
    public Map<String, Object> campaignDetail(Long tenantId, Long currentUserId, String roleCode, Long campaignId) {
        Campaign campaign = loadTenantCampaign(tenantId, campaignId);
        if (!canReadOwner(campaign, currentUserId, roleCode)) {
            throw new IllegalArgumentException("Campaign 不存在或无权访问");
        }
        Map<String, Object> row = campaignRow(campaign);
        row.putAll(campaignLeadStats(tenantId, campaignId));
        return row;
    }

    /**
     * 创建当前租户 Campaign，租户和创建人均来自服务端上下文，前端提交的租户字段会被忽略。
     */
    public Map<String, Object> createCampaign(Long tenantId, Long actorUserId, Map<String, Object> body) {
        Map<String, Object> input = requiredBody(body);
        String code = requiredText(input.get("campaignCode"), "Campaign 编码不能为空");
        String name = requiredText(input.get("campaignName"), "Campaign 名称不能为空");
        LocalDateTime startAt = optionalDateTime(input.get("startAt"), "Campaign 开始时间格式必须是 yyyy-MM-ddTHH:mm:ss");
        LocalDateTime endAt = optionalDateTime(input.get("endAt"), "Campaign 结束时间格式必须是 yyyy-MM-ddTHH:mm:ss");
        validateTimeWindow(startAt, endAt);
        Long budgetCent = nonNegativeLong(input.get("budgetCent"), "Campaign 预算金额不能为负数");
        Campaign campaign = new Campaign(null, tenantId, code, name, actorUserId);
        campaign.updateProfile(name, optionalText(input.get("source")), optionalText(input.get("channel")),
                optionalText(input.get("batchCode")), optionalLong(input.get("ownerUserId")), budgetCent,
                normalizeBudgetType(input.get("budgetType")), startAt, endAt, optionalText(input.get("remark")));
        requireCampaignMapper().insert(campaign);
        writeAudit(tenantId, actorUserId, "campaign.created", campaign.getId(), "Campaign " + code + " 已创建");
        return campaignRow(campaign);
    }

    /**
     * 编辑当前租户 Campaign，更新前先按租户锁定对象，避免跨租户修改活动配置。
     */
    public Map<String, Object> updateCampaign(Long tenantId, Long actorUserId, Long campaignId, Map<String, Object> body) {
        Campaign campaign = loadTenantCampaign(tenantId, campaignId);
        Map<String, Object> input = requiredBody(body);
        String name = requiredText(input.get("campaignName"), "Campaign 名称不能为空");
        LocalDateTime startAt = optionalDateTime(input.get("startAt"), "Campaign 开始时间格式必须是 yyyy-MM-ddTHH:mm:ss");
        LocalDateTime endAt = optionalDateTime(input.get("endAt"), "Campaign 结束时间格式必须是 yyyy-MM-ddTHH:mm:ss");
        validateTimeWindow(startAt, endAt);
        campaign.updateProfile(name, optionalText(input.get("source")), optionalText(input.get("channel")),
                optionalText(input.get("batchCode")), optionalLong(input.get("ownerUserId")),
                nonNegativeLong(input.get("budgetCent"), "Campaign 预算金额不能为负数"),
                normalizeBudgetType(input.get("budgetType")), startAt, endAt, optionalText(input.get("remark")));
        updateTenantCampaign(tenantId, campaign);
        writeAudit(tenantId, actorUserId, "campaign.updated", campaign.getId(),
                "Campaign " + campaign.getCampaignCode() + " 已更新");
        return campaignRow(campaign);
    }

    /**
     * 启停当前租户 Campaign，只允许进入草稿、启用、停用三种站内状态。
     */
    public Map<String, Object> changeCampaignStatus(Long tenantId, Long actorUserId, Long campaignId, String status) {
        Campaign campaign = loadTenantCampaign(tenantId, campaignId);
        campaign.changeStatus(normalizeStatus(status));
        updateTenantCampaign(tenantId, campaign);
        writeAudit(tenantId, actorUserId, "campaign.status_changed", campaign.getId(),
                "Campaign " + campaign.getCampaignCode() + " 状态变更为 " + campaign.getStatus());
        return campaignRow(campaign);
    }

    /**
     * 构造 Campaign 查询条件，租户条件始终优先追加，负责人范围只使用服务端角色上下文计算。
     */
    private QueryWrapper<Campaign> campaignQuery(Long tenantId, Long currentUserId, String roleCode, Long ownerUserId) {
        QueryWrapper<Campaign> query = new QueryWrapper<Campaign>().eq("tenant_id", tenantId);
        if (isAllScope(roleCode)) {
            if (ownerUserId != null) {
                query.eq("owner_user_id", ownerUserId);
            }
        } else {
            query.eq("owner_user_id", currentUserId);
        }
        return query;
    }

    /**
     * 追加关键词、状态、来源和渠道筛选，所有筛选都叠加在租户条件之后。
     */
    private void applyTextFilters(QueryWrapper<Campaign> query, String keyword, String status,
                                  String source, String channel) {
        String normalizedKeyword = optionalText(keyword);
        if (normalizedKeyword != null) {
            query.and(wrapper -> wrapper.like("campaign_name", normalizedKeyword)
                    .or().like("campaign_code", normalizedKeyword));
        }
        String normalizedStatus = optionalText(status);
        if (normalizedStatus != null) {
            query.eq("status", normalizeStatus(normalizedStatus));
        }
        String normalizedSource = optionalText(source);
        if (normalizedSource != null) {
            query.eq("source", normalizedSource);
        }
        String normalizedChannel = optionalText(channel);
        if (normalizedChannel != null) {
            query.eq("channel", normalizedChannel);
        }
    }

    /**
     * 追加 Campaign 时间窗口筛选，开始和结束时间格式错误时返回稳定业务错误。
     */
    private void applyTimeWindowFilters(QueryWrapper<Campaign> query, String startAt, String endAt) {
        LocalDateTime parsedStart = optionalDateTime(startAt, "Campaign 筛选开始时间格式必须是 yyyy-MM-ddTHH:mm:ss");
        LocalDateTime parsedEnd = optionalDateTime(endAt, "Campaign 筛选结束时间格式必须是 yyyy-MM-ddTHH:mm:ss");
        validateTimeWindow(parsedStart, parsedEnd);
        if (parsedStart != null) {
            query.ge("start_at", parsedStart);
        }
        if (parsedEnd != null) {
            query.le("end_at", parsedEnd);
        }
    }

    /**
     * 按租户和 Campaign 编号读取对象，后续更新必须复用同一租户条件。
     */
    private Campaign loadTenantCampaign(Long tenantId, Long campaignId) {
        Campaign campaign = requireCampaignMapper().selectOne(new QueryWrapper<Campaign>()
                .eq("tenant_id", tenantId)
                .eq("id", campaignId));
        if (campaign == null || !tenantId.equals(campaign.getTenantId())) {
            throw new IllegalArgumentException("Campaign 不存在或无权访问");
        }
        return campaign;
    }

    /**
     * 按当前租户和 Campaign 编号更新对象，避免前置读取后退化成只按主键写入。
     */
    private void updateTenantCampaign(Long tenantId, Campaign campaign) {
        requireCampaignMapper().update(campaign, new QueryWrapper<Campaign>()
                .eq("tenant_id", tenantId)
                .eq("id", campaign.getId()));
    }

    /**
     * 将 Campaign 实体转换为前端和报表可复用的有序字段。
     */
    private Map<String, Object> campaignRow(Campaign campaign) {
        return row("id", campaign.getId(), "tenantId", campaign.getTenantId(),
                "campaignCode", campaign.getCampaignCode(), "campaignName", campaign.getCampaignName(),
                "source", campaign.getSource(), "channel", campaign.getChannel(),
                "batchCode", campaign.getBatchCode(), "ownerUserId", campaign.getOwnerUserId(),
                "budgetCent", campaign.getBudgetCent(), "budgetType", campaign.getBudgetType(),
                "status", campaign.getStatus(), "startAt", campaign.getStartAt(), "endAt", campaign.getEndAt(),
                "remark", campaign.getRemark(), "createdByUserId", campaign.getCreatedByUserId(),
                "createdAt", campaign.getCreatedAt(), "updatedAt", campaign.getUpdatedAt());
    }

    /**
     * 汇总当前租户当前 Campaign 的线索和转化结果，统计口径在后端绑定租户与活动编号。
     */
    private Map<String, Object> campaignLeadStats(Long tenantId, Long campaignId) {
        if (leadMapper == null) {
            return row("leadCount", 0, "convertedLeadCount", 0, "conversionRatePercent", 0, "totalLeadScore", 0);
        }
        List<Lead> leads = leadMapper.selectList(new QueryWrapper<Lead>()
                .eq("tenant_id", tenantId)
                .eq("campaign_id", campaignId));
        int leadCount = 0;
        int convertedLeadCount = 0;
        int totalLeadScore = 0;
        int slaDueLeadCount = 0;
        int firstRespondedLeadCount = 0;
        for (Lead lead : leads == null ? new ArrayList<Lead>() : leads) {
            if (lead == null || !tenantId.equals(lead.getTenantId()) || !campaignId.equals(lead.getCampaignId())) {
                continue;
            }
            leadCount++;
            if ("converted".equals(lead.getStatus()) || lead.getConvertedCustomerId() != null) {
                convertedLeadCount++;
            }
            totalLeadScore += lead.getLeadScore() == null ? 0 : lead.getLeadScore();
            if (lead.getSlaDeadlineAt() != null) {
                slaDueLeadCount++;
            }
            if (lead.getFirstResponseAt() != null) {
                firstRespondedLeadCount++;
            }
        }
        int conversionRatePercent = leadCount == 0 ? 0 : Math.round((convertedLeadCount * 100.0f) / leadCount);
        int averageLeadScore = leadCount == 0 ? 0 : Math.round((totalLeadScore * 1.0f) / leadCount);
        int responseRatePercent = leadCount == 0 ? 0 : Math.round((firstRespondedLeadCount * 100.0f) / leadCount);
        return row("leadCount", leadCount, "convertedLeadCount", convertedLeadCount,
                "conversionRatePercent", conversionRatePercent, "totalLeadScore", totalLeadScore,
                "averageLeadScore", averageLeadScore, "slaDueLeadCount", slaDueLeadCount,
                "firstRespondedLeadCount", firstRespondedLeadCount, "responseRatePercent", responseRatePercent);
    }

    /**
     * 写入 Campaign 关键动作审计，Mapper 缺失时保持轻量测试环境兼容。
     */
    private void writeAudit(Long tenantId, Long actorUserId, String action, Long objectId, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        AuditLog auditLog = new AuditLog(null, tenantId, actorUserId, action, detail);
        auditLog.markObject("campaign", objectId, "normal");
        auditLogMapper.insert(auditLog);
    }

    /**
     * 判断当前角色是否具备全租户 Campaign 读取能力。
     */
    private boolean isAllScope(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode)
                || "tenant_admin".equals(roleCode);
    }

    /**
     * 对 Mapper 返回结果做租户防御校验，避免异常桩或脏数据混入其他租户。
     */
    private boolean isCurrentTenant(Campaign campaign, Long tenantId) {
        return campaign != null && tenantId.equals(campaign.getTenantId());
    }

    /**
     * 对 Mapper 返回结果做负责人防御校验，普通成员只能读取本人负责 Campaign。
     */
    private boolean canReadOwner(Campaign campaign, Long currentUserId, String roleCode) {
        return isAllScope(roleCode) || (campaign != null && currentUserId != null
                && currentUserId.equals(campaign.getOwnerUserId()));
    }

    /**
     * 规范化 Campaign 状态，只允许站内管理需要的三种状态。
     */
    private String normalizeStatus(Object value) {
        String status = requiredText(value, "Campaign 状态不能为空");
        if ("draft".equals(status) || "active".equals(status) || "inactive".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("Campaign 状态只能是 draft、active 或 inactive");
    }

    /**
     * 规范化预算口径，保留人工录入、计划预算和实际消耗三种站内口径。
     */
    private String normalizeBudgetType(Object value) {
        String type = optionalText(value);
        if (type == null) {
            return "manual";
        }
        if ("manual".equals(type) || "planned".equals(type) || "actual".equals(type)) {
            return type;
        }
        throw new IllegalArgumentException("Campaign 预算口径只能是 manual、planned 或 actual");
    }

    /**
     * 校验 Campaign 开始和结束时间窗口，避免统计窗口反向。
     */
    private void validateTimeWindow(LocalDateTime startAt, LocalDateTime endAt) {
        if (startAt != null && endAt != null && endAt.isBefore(startAt)) {
            throw new IllegalArgumentException("Campaign 结束时间不能早于开始时间");
        }
    }

    /**
     * 读取非负长整数，空值按 0 处理，预算金额不允许负数。
     */
    private Long nonNegativeLong(Object value, String message) {
        Long parsed = optionalLong(value);
        if (parsed == null) {
            return 0L;
        }
        if (parsed < 0L) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    /**
     * 读取可选长整数，空白值返回空。
     */
    private Long optionalLong(Object value) {
        String text = optionalText(value);
        return text == null ? null : Long.valueOf(text);
    }

    /**
     * 读取可选时间，入参为空时返回空。
     */
    private LocalDateTime optionalDateTime(Object value, String message) {
        String text = optionalText(value);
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
     * 校验请求体存在，避免空请求导致空指针。
     */
    private Map<String, Object> requiredBody(Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return body;
    }

    /**
     * 读取必填文本并统一去除首尾空白。
     */
    private String requiredText(Object value, String message) {
        String text = optionalText(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 读取可选文本，空白统一视为未填写。
     */
    private String optionalText(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 获取 Campaign Mapper，Campaign 查询和写入必须真实访问活动表。
     */
    private CampaignMapper requireCampaignMapper() {
        CampaignMapper mapper = campaignMapperProvider == null ? null : campaignMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("Campaign 组件不可用");
        }
        return mapper;
    }

    /**
     * 按顺序构造接口返回行，保持 Campaign 响应字段稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
