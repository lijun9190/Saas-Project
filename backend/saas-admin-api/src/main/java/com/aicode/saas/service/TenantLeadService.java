package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.LeadFollowRecordMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadFollowRecord;
import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户线索服务，负责当前租户线索查询、分页、质量摘要和重复线索检测等线索领域业务。
 */
@Service
public class TenantLeadService {
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private LeadFollowRecordMapper leadFollowRecordMapper;
    private ObjectProvider<RbacPermissionService> rbacPermissionServiceProvider;
    private ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider;
    private RuntimeModeGuard runtimeModeGuard = new RuntimeModeGuard(RuntimeModeGuard.REAL);

    /**
     * 注入线索 Mapper，真实模式列表、分页和统计入口都必须基于真实数据源。
     */
    public TenantLeadService(ObjectProvider<LeadMapper> leadMapperProvider) {
        this.leadMapperProvider = leadMapperProvider;
    }

    /**
     * 注入线索跟进记录 Mapper，用于列表和重复检测中补充最近跟进摘要。
     */
    @Autowired(required = false)
    public void setLeadFollowRecordMapper(LeadFollowRecordMapper leadFollowRecordMapper) {
        this.leadFollowRecordMapper = leadFollowRecordMapper;
    }

    /**
     * 注入 CRM 数据范围依赖，线索列表和统计必须按角色数据范围收敛负责人集合。
     */
    @Autowired(required = false)
    public void setDataScopeDependencies(ObjectProvider<RbacPermissionService> rbacPermissionServiceProvider,
                                         ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                         ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider) {
        this.rbacPermissionServiceProvider = rbacPermissionServiceProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.tenantDepartmentMapperProvider = tenantDepartmentMapperProvider;
    }

    /**
     * 注入统一运行模式守卫，固定线索只允许显式演示模式使用。
     */
    @Autowired
    public void setRuntimeModeGuard(RuntimeModeGuard runtimeModeGuard) {
        this.runtimeModeGuard = runtimeModeGuard;
    }

    /**
     * 查询租户线索列表，优先从 crm_lead 表按当前租户读取，避免继续依赖固定演示数据。
     */
    public List<Map<String, Object>> tenantLeads(Long tenantId) {
        return tenantLeads(tenantId, null);
    }

    /**
     * 查询租户线索列表，可在当前租户范围内按线索名称或来源做关键字搜索。
     */
    public List<Map<String, Object>> tenantLeads(Long tenantId, String keyword) {
        return tenantLeads(tenantId, keyword, null, null);
    }

    /**
     * 查询租户线索列表，普通成员只能读取本人负责线索，owner/admin 保留当前租户全量视图。
     */
    public List<Map<String, Object>> tenantLeads(Long tenantId, String keyword,
                                                 Long currentUserId, String roleCode) {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper == null) {
            requireRealDependency(leadMapper, "线索查询组件不可用");
            return demoTenantLeads(tenantId);
        }
        QueryWrapper<Lead> query = tenantLeadQuery(tenantId, keyword,
                effectiveCrmOwnerScope(tenantId, currentUserId, roleCode, null)).orderByDesc("created_at");
        List<Lead> persistedLeads = leadMapper.selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        if (persistedLeads == null) {
            return rows;
        }
        for (Lead lead : persistedLeads) {
            rows.add(leadRow(lead));
        }
        return rows;
    }

    /**
     * 返回显式演示模式使用的固定线索，真实空库不会进入该路径。
     */
    private List<Map<String, Object>> demoTenantLeads(Long tenantId) {
        requireDemoFallbackAllowed("真实运行模式禁止返回演示线索");
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("tenantId", tenantId, "id", 1L, "name", "海风制造", "source", "官网表单",
                "owner", "林一", "status", "new"));
        rows.add(row("tenantId", tenantId, "id", 2L, "name", "云杉贸易", "source", "展会",
                "owner", "销售A", "status", "following"));
        return rows;
    }

    /**
     * 真实模式校验必需依赖，非 Spring 直接构造实例同样默认失败关闭。
     */
    private void requireRealDependency(Object dependency, String message) {
        runtimeModeGuard.requireDependency(dependency, message);
    }

    /**
     * 仅允许显式 demo 模式使用固定线索。
     */
    private void requireDemoFallbackAllowed(String message) {
        runtimeModeGuard.requireDemoFallbackAllowed(message);
    }

    /**
     * 分页查询当前租户线索列表，分页查询仍必须携带 tenant_id 条件，状态、来源和负责人筛选不得扩大数据范围。
     */
    public Map<String, Object> tenantLeadsPage(Long tenantId, String keyword, String status, String source,
                                               Long ownerUserId, long page, long pageSize) {
        return tenantLeadsPage(tenantId, keyword, status, source, ownerUserId, page, pageSize, null, null);
    }

    /**
     * 分页查询当前租户线索，普通成员忽略前端 ownerUserId 并强制使用当前用户作为负责人范围。
     */
    public Map<String, Object> tenantLeadsPage(Long tenantId, String keyword, String status, String source,
                                               Long ownerUserId, long page, long pageSize,
                                               Long currentUserId, String roleCode) {
        return tenantLeadsPage(tenantId, keyword, status, source, ownerUserId, null, null, null, null,
                page, pageSize, currentUserId, roleCode);
    }

    /**
     * 分页查询当前租户线索池，支持销售日常视图、未跟进风险和创建时间筛选。
     */
    public Map<String, Object> tenantLeadsPage(Long tenantId, String keyword, String status, String source,
                                               Long ownerUserId, String viewScope, String followScope,
                                               String createdStart, String createdEnd, long page, long pageSize,
                                               Long currentUserId, String roleCode) {
        LeadMapper leadMapper = requireLeadMapper();
        long normalizedPage = normalizePageNumber(page);
        long normalizedPageSize = normalizePageSize(pageSize);
        String normalizedViewScope = normalizeLeadViewScope(viewScope);
        List<Long> ownerScope = effectiveLeadPoolOwnerScope(tenantId, currentUserId, roleCode, ownerUserId,
                normalizedViewScope);
        boolean unassignedOnly = ownerScope == null && "unassigned".equals(normalizedViewScope);
        QueryWrapper<Lead> query = tenantLeadQuery(tenantId, keyword, status, source,
                ownerScope, unassignedOnly, followScope, createdStart, createdEnd).orderByDesc("created_at");
        Page<Lead> pageResult = leadMapper.selectPage(new Page<Lead>(normalizedPage, normalizedPageSize), query);
        List<Map<String, Object>> records = new ArrayList<>();
        for (Lead lead : pageResult.getRecords()) {
            records.add(leadRow(lead));
        }
        return row(
                "records", records,
                "total", pageResult.getTotal(),
                "page", pageResult.getCurrent(),
                "pageSize", pageResult.getSize()
        );
    }

    /**
     * 汇总当前登录用户可见线索质量，来源聚合和重复名称都必须先限定在服务端租户与数据权限范围内。
     */
    public Map<String, Object> tenantLeadQualitySummary(Long tenantId, Long currentUserId, String roleCode) {
        LeadMapper leadMapper = requireLeadMapper();
        QueryWrapper<Lead> query = tenantLeadQuery(tenantId, null,
                effectiveCrmOwnerScope(tenantId, currentUserId, roleCode, null)).orderByDesc("created_at");
        List<Lead> leads = leadMapper.selectList(query);
        List<Lead> safeLeads = leads == null ? new ArrayList<Lead>() : leads;
        return row(
                "totalCount", safeLeads.size(),
                "sourceStats", leadSourceStats(safeLeads),
                "campaignStats", leadCampaignStats(safeLeads),
                "responseMetrics", leadResponseMetrics(safeLeads),
                "duplicateNameGroups", duplicateLeadNameGroups(safeLeads)
        );
    }

    /**
     * 检测当前登录用户可见范围内的重复线索，按名称、手机号和邮箱分别分组。
     */
    public Map<String, Object> tenantLeadDuplicates(Long tenantId, Long currentUserId, String roleCode) {
        return tenantLeadDuplicates(tenantId, currentUserId, roleCode, null);
    }

    /**
     * 检测当前登录用户可见范围内的重复线索，可按租户选择的单一或组合规则收敛重复分组。
     */
    public Map<String, Object> tenantLeadDuplicates(Long tenantId, Long currentUserId, String roleCode,
                                                    String duplicateRule) {
        LeadMapper leadMapper = requireLeadMapper();
        QueryWrapper<Lead> query = tenantLeadQuery(tenantId, null,
                effectiveCrmOwnerScope(tenantId, currentUserId, roleCode, null)).orderByDesc("created_at");
        List<Lead> leads = leadMapper.selectList(query);
        List<Lead> safeLeads = leads == null ? new ArrayList<Lead>() : leads;
        String selectedRuleName = normalizeSelectedDuplicateRuleName(duplicateRule);
        List<String> selectedRules = normalizeDuplicateRules(selectedRuleName);
        List<Map<String, Object>> duplicateGroups = new ArrayList<>();
        for (String selectedRule : selectedRules) {
            if ("name".equals(selectedRule)) {
                duplicateGroups.addAll(duplicateLeadGroupsByName(safeLeads));
            } else if ("phone".equals(selectedRule) || "email".equals(selectedRule)) {
                duplicateGroups.addAll(duplicateLeadGroupsByContact(safeLeads, selectedRule));
            } else {
                duplicateGroups.addAll(duplicateLeadGroupsByComposite(safeLeads, selectedRule));
            }
        }
        return row(
                "supportedTypes", supportedDuplicateTypes(),
                "selectedRule", selectedRuleName,
                "duplicateGroups", duplicateGroups
        );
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
     * 按来源统计线索数量，空来源归入未标注，便于销售主管发现导入或录入质量问题。
     */
    private List<Map<String, Object>> leadSourceStats(List<Lead> leads) {
        Map<String, LeadStatsCounter> sourceCounters = new LinkedHashMap<>();
        for (Lead lead : leads) {
            String source = optionalString(lead.getSource());
            String sourceName = source == null ? "未标注" : source;
            sourceCounters.computeIfAbsent(sourceName, key -> new LeadStatsCounter()).append(lead);
        }
        List<Map<String, Object>> stats = new ArrayList<>();
        sourceCounters.entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, LeadStatsCounter>>comparingInt(entry -> entry.getValue().leadCount).reversed()
                        .thenComparing(Map.Entry::getKey))
                .forEach(entry -> {
                    Map<String, Object> row = entry.getValue().toRow();
                    row.put("source", entry.getKey());
                    row.put("count", row.get("leadCount"));
                    row.remove("sampleCampaign");
                    stats.add(row);
                });
        return stats;
    }

    /**
     * 按 Campaign 汇总当前可见线索质量，统计输入已由调用方按租户和负责人范围过滤。
     */
    private List<Map<String, Object>> leadCampaignStats(List<Lead> leads) {
        Map<String, LeadStatsCounter> campaignCounters = new LinkedHashMap<>();
        Map<String, Long> campaignIds = new LinkedHashMap<>();
        for (Lead lead : leads) {
            String campaignName = optionalString(lead.getCampaign());
            Long campaignId = lead.getCampaignId();
            String key = campaignId == null ? "none:" + (campaignName == null ? "未关联" : campaignName) : "id:" + campaignId;
            campaignCounters.computeIfAbsent(key, item -> new LeadStatsCounter()).append(lead);
            campaignIds.putIfAbsent(key, campaignId);
        }
        List<Map<String, Object>> stats = new ArrayList<>();
        campaignCounters.entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, LeadStatsCounter>>comparingInt(entry -> entry.getValue().leadCount).reversed()
                        .thenComparing(Map.Entry::getKey))
                .forEach(entry -> {
                    Map<String, Object> row = entry.getValue().toRow();
                    row.put("campaignId", campaignIds.get(entry.getKey()));
                    row.put("campaign", campaignNameForCounter(entry.getKey(), row));
                    row.remove("sampleCampaign");
                    stats.add(row);
                });
        return stats;
    }

    /**
     * 汇总响应时效指标，用于页面和报表确认 SLA 与首次响应口径来自后端。
     */
    private Map<String, Object> leadResponseMetrics(List<Lead> leads) {
        LeadStatsCounter counter = new LeadStatsCounter();
        for (Lead lead : leads) {
            counter.append(lead);
        }
        Map<String, Object> row = counter.toRow();
        row.remove("sampleCampaign");
        return row;
    }

    /**
     * 从 Campaign 聚合键和首条线索摘要恢复展示名称，未关联活动统一归入未关联。
     */
    private String campaignNameForCounter(String key, Map<String, Object> row) {
        Object sampleCampaign = row.get("sampleCampaign");
        if (sampleCampaign != null && !String.valueOf(sampleCampaign).trim().isEmpty()) {
            return String.valueOf(sampleCampaign);
        }
        return key.startsWith("none:") ? key.substring("none:".length()) : "Campaign " + row.get("campaignId");
    }

    /**
     * 线索质量统计计数器，统一计算数量、转化、评分和首次响应口径。
     */
    private class LeadStatsCounter {
        private int leadCount;
        private int convertedLeadCount;
        private int totalLeadScore;
        private int slaDueLeadCount;
        private int firstRespondedLeadCount;
        private String sampleCampaign;

        /**
         * 追加一条已通过租户和数据范围过滤的线索，避免聚合逻辑重新读取数据。
         */
        private void append(Lead lead) {
            if (lead == null) {
                return;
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
            if (sampleCampaign == null && optionalString(lead.getCampaign()) != null) {
                sampleCampaign = optionalString(lead.getCampaign());
            }
        }

        /**
         * 输出稳定统计字段，供来源、Campaign 和整体响应指标复用。
         */
        private Map<String, Object> toRow() {
            return row(
                    "leadCount", leadCount,
                    "convertedLeadCount", convertedLeadCount,
                    "conversionRatePercent", leadCount == 0 ? 0 : Math.round((convertedLeadCount * 100.0f) / leadCount),
                    "totalLeadScore", totalLeadScore,
                    "averageLeadScore", leadCount == 0 ? 0 : Math.round((totalLeadScore * 1.0f) / leadCount),
                    "slaDueLeadCount", slaDueLeadCount,
                    "firstRespondedLeadCount", firstRespondedLeadCount,
                    "responseRatePercent", leadCount == 0 ? 0 : Math.round((firstRespondedLeadCount * 100.0f) / leadCount),
                    "sampleCampaign", sampleCampaign
            );
        }
    }

    /**
     * 按线索名称查找重复分组，只返回同名数量大于 1 的分组，供前端提示销售去重。
     */
    private List<Map<String, Object>> duplicateLeadNameGroups(List<Lead> leads) {
        Map<String, List<Long>> nameToLeadIds = new LinkedHashMap<>();
        for (Lead lead : leads) {
            String name = optionalString(lead.getName());
            if (name == null) {
                continue;
            }
            nameToLeadIds.computeIfAbsent(name, key -> new ArrayList<>()).add(lead.getId());
        }
        List<Map<String, Object>> groups = new ArrayList<>();
        nameToLeadIds.entrySet().stream()
                .filter(entry -> entry.getValue().size() > 1)
                .sorted(Comparator.<Map.Entry<String, List<Long>>>comparingInt(entry -> entry.getValue().size())
                        .reversed()
                        .thenComparing(Map.Entry::getKey))
                .forEach(entry -> groups.add(row(
                        "name", entry.getKey(),
                        "count", entry.getValue().size(),
                        "leadIds", entry.getValue()
                )));
        return groups;
    }

    /**
     * 按标准化后的线索名称构造重复检测结果，保留后续按手机号、邮箱等类型扩展的统一结构。
     */
    private List<Map<String, Object>> duplicateLeadGroupsByName(List<Lead> leads) {
        Map<String, List<Lead>> nameToLeads = new LinkedHashMap<>();
        for (Lead lead : leads) {
            String name = optionalString(lead.getName());
            if (name == null) {
                continue;
            }
            nameToLeads.computeIfAbsent(name, key -> new ArrayList<>()).add(lead);
        }
        List<Map<String, Object>> groups = new ArrayList<>();
        nameToLeads.entrySet().stream()
                .filter(entry -> entry.getValue().size() > 1)
                .sorted(Comparator.<Map.Entry<String, List<Lead>>>comparingInt(entry -> entry.getValue().size())
                        .reversed()
                        .thenComparing(Map.Entry::getKey))
                .forEach(entry -> groups.add(row(
                        "duplicateKey", entry.getKey(),
                        "duplicateType", "name",
                        "count", entry.getValue().size(),
                        "leadIds", duplicateLeadIds(entry.getValue()),
                        "leads", duplicateLeadRows(entry.getValue())
                )));
        return groups;
    }

    /**
     * 按联系方式构造重复线索分组，忽略空值，邮箱统一小写后比较，避免大小写差异造成漏检。
     */
    private List<Map<String, Object>> duplicateLeadGroupsByContact(List<Lead> leads, String duplicateType) {
        Map<String, List<Lead>> contactToLeads = new LinkedHashMap<>();
        for (Lead lead : leads) {
            String contact = duplicateLeadValue(lead, duplicateType);
            if (contact == null) {
                continue;
            }
            contactToLeads.computeIfAbsent(contact, key -> new ArrayList<>()).add(lead);
        }
        List<Map<String, Object>> groups = new ArrayList<>();
        contactToLeads.entrySet().stream()
                .filter(entry -> entry.getValue().size() > 1)
                .sorted(Comparator.<Map.Entry<String, List<Lead>>>comparingInt(entry -> entry.getValue().size())
                        .reversed()
                        .thenComparing(Map.Entry::getKey))
                .forEach(entry -> groups.add(row(
                        "duplicateKey", entry.getKey(),
                        "duplicateType", duplicateType,
                        "count", entry.getValue().size(),
                        "leadIds", duplicateLeadIds(entry.getValue()),
                        "leads", duplicateLeadRows(entry.getValue())
                )));
        return groups;
    }

    /**
     * 按组合规则构造重复线索分组，只有组合内每个字段都有值且组合值一致时才判定为重复。
     */
    private List<Map<String, Object>> duplicateLeadGroupsByComposite(List<Lead> leads, String duplicateType) {
        Map<String, List<Lead>> compositeToLeads = new LinkedHashMap<>();
        for (Lead lead : leads) {
            String compositeValue = duplicateLeadCompositeValue(lead, duplicateType);
            if (compositeValue == null) {
                continue;
            }
            compositeToLeads.computeIfAbsent(compositeValue, key -> new ArrayList<>()).add(lead);
        }
        List<Map<String, Object>> groups = new ArrayList<>();
        compositeToLeads.entrySet().stream()
                .filter(entry -> entry.getValue().size() > 1)
                .sorted(Comparator.<Map.Entry<String, List<Lead>>>comparingInt(entry -> entry.getValue().size())
                        .reversed()
                        .thenComparing(Map.Entry::getKey))
                .forEach(entry -> groups.add(row(
                        "duplicateKey", entry.getKey(),
                        "duplicateType", duplicateType,
                        "count", entry.getValue().size(),
                        "leadIds", duplicateLeadIds(entry.getValue()),
                        "leads", duplicateLeadRows(entry.getValue())
                )));
        return groups;
    }

    /**
     * 提取重复组内线索编号，供后续前端列表和合并接口直接定位候选线索。
     */
    private List<Long> duplicateLeadIds(List<Lead> leads) {
        List<Long> leadIds = new ArrayList<>();
        for (Lead lead : leads) {
            leadIds.add(lead.getId());
        }
        return leadIds;
    }

    /**
     * 返回重复检测所需的最小线索字段，避免把租户内部不需要展示的字段暴露给清洗入口。
     */
    private List<Map<String, Object>> duplicateLeadRows(List<Lead> leads) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Lead lead : leads) {
            rows.add(duplicateLeadRow(lead));
        }
        return rows;
    }

    /**
     * 构造重复检测列表中的单条线索展示数据，并复用最近跟进摘要帮助销售判断保留哪条线索。
     */
    private Map<String, Object> duplicateLeadRow(Lead lead) {
        Map<String, Object> followSummary = leadFollowSummary(lead);
        return row(
                "id", lead.getId(),
                "name", lead.getName(),
                "company", lead.getCompany(),
                "source", lead.getSource(),
                "phone", lead.getPhone(),
                "email", lead.getEmail(),
                "remark", lead.getRemark(),
                "channel", lead.getChannel(),
                "campaign", lead.getCampaign(),
                "campaignId", lead.getCampaignId(),
                "nurtureStage", lead.getNurtureStage(),
                "leadScore", lead.getLeadScore(),
                "slaDeadlineAt", lead.getSlaDeadlineAt(),
                "firstResponseAt", lead.getFirstResponseAt(),
                "invalidReason", lead.getInvalidReason(),
                "ownerUserId", lead.getOwnerUserId(),
                "status", lead.getStatus(),
                "createdAt", lead.getCreatedAt(),
                "lastFollowAt", followSummary.get("lastFollowAt"),
                "unfollowedDays", followSummary.get("unfollowedDays")
        );
    }

    /**
     * 读取线索重复维度值，邮箱统一小写比较，名称和电话复用去空白后的展示值。
     */
    private String duplicateLeadValue(Lead lead, String duplicateType) {
        if ("phone".equals(duplicateType)) {
            return normalizeLeadPhoneForCompare(lead.getPhone());
        }
        if ("email".equals(duplicateType)) {
            return normalizeLeadEmailForCompare(lead.getEmail());
        }
        return optionalString(lead.getName());
    }

    /**
     * 读取组合重复规则值，组合内任一字段为空时不参与该规则判断，避免弱匹配造成误合并。
     */
    private String duplicateLeadCompositeValue(Lead lead, String duplicateType) {
        String name = optionalString(lead.getName());
        String phone = normalizeLeadPhoneForCompare(lead.getPhone());
        String email = normalizeLeadEmailForCompare(lead.getEmail());
        if ("name_phone".equals(duplicateType) && name != null && phone != null) {
            return name + " / " + phone;
        }
        if ("name_email".equals(duplicateType) && name != null && email != null) {
            return name + " / " + email;
        }
        if ("name_phone_email".equals(duplicateType) && name != null && phone != null && email != null) {
            return name + " / " + phone + " / " + email;
        }
        return null;
    }

    /**
     * 构造线索列表查询条件，并按调用方传入的负责人范围追加最小数据权限过滤。
     */
    private QueryWrapper<Lead> tenantLeadQuery(Long tenantId, String keyword, List<Long> ownerUserIds) {
        return tenantLeadQuery(tenantId, keyword, null, null, ownerUserIds);
    }

    /**
     * 构造线索查询条件，负责人筛选只接受后端解析后的成员编号并继续服从当前租户边界。
     */
    private QueryWrapper<Lead> tenantLeadQuery(Long tenantId, String keyword, String status,
                                               String source, List<Long> ownerUserIds) {
        return tenantLeadQuery(tenantId, keyword, status, source, ownerUserIds, false, null, null, null);
    }

    /**
     * 构造线索池查询条件，销售视图、未跟进风险和创建时间都必须叠加在当前租户范围内。
     */
    private QueryWrapper<Lead> tenantLeadQuery(Long tenantId, String keyword, String status, String source,
                                               List<Long> ownerUserIds, boolean unassignedOnly, String followScope,
                                               String createdStart, String createdEnd) {
        QueryWrapper<Lead> query = tenantScope(tenantId).leadQueryWithOwners(ownerUserIds);
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        if (!normalizedKeyword.isEmpty()) {
            // 搜索条件必须附着在当前租户条件之后，避免关键字查询扩大到其他企业线索。
            query.and(wrapper -> wrapper.like("name", normalizedKeyword).or().like("source", normalizedKeyword));
        }
        String normalizedStatus = normalizeLeadStatus(status);
        if (normalizedStatus != null) {
            query.eq("status", normalizedStatus);
        }
        String normalizedSource = optionalString(source);
        if (normalizedSource != null) {
            // 来源筛选用于列表下拉的精确匹配，必须继续追加在 tenant_id 条件之后。
            query.eq("source", normalizedSource);
        }
        if (unassignedOnly) {
            query.isNull("owner_user_id");
        }
        LocalDate parsedCreatedStart = optionalLocalDate(createdStart, "线索创建开始日期格式必须是 yyyy-MM-dd");
        LocalDate parsedCreatedEnd = optionalLocalDate(createdEnd, "线索创建结束日期格式必须是 yyyy-MM-dd");
        if (parsedCreatedStart != null && parsedCreatedEnd != null && parsedCreatedStart.isAfter(parsedCreatedEnd)) {
            throw new IllegalArgumentException("线索创建开始日期不能晚于结束日期");
        }
        if (parsedCreatedStart != null) {
            query.ge("created_at", parsedCreatedStart.atStartOfDay());
        }
        if (parsedCreatedEnd != null) {
            query.lt("created_at", parsedCreatedEnd.plusDays(1).atStartOfDay());
        }
        applyLeadFollowScope(query, followScope);
        return query;
    }

    /**
     * 按线索跟进状态追加风险筛选，未跟进和逾期都在当前线索租户范围内用子查询判断。
     */
    private void applyLeadFollowScope(QueryWrapper<Lead> query, String followScope) {
        String normalizedScope = normalizeLeadFollowScope(followScope);
        if (normalizedScope == null) {
            return;
        }
        if ("unfollowed".equals(normalizedScope)) {
            query.apply("NOT EXISTS (SELECT 1 FROM crm_lead_follow_record lfr WHERE lfr.tenant_id = crm_lead.tenant_id AND lfr.lead_id = crm_lead.id)");
            return;
        }
        if ("overdue".equals(normalizedScope)) {
            LocalDateTime threshold = LocalDate.now().minusDays(3).plusDays(1).atStartOfDay();
            query.ne("status", "converted")
                    .apply("(NOT EXISTS (SELECT 1 FROM crm_lead_follow_record lfr WHERE lfr.tenant_id = crm_lead.tenant_id AND lfr.lead_id = crm_lead.id) OR NOT EXISTS (SELECT 1 FROM crm_lead_follow_record recent_lfr WHERE recent_lfr.tenant_id = crm_lead.tenant_id AND recent_lfr.lead_id = crm_lead.id AND recent_lfr.followed_at >= {0}))", threshold);
        }
    }

    /**
     * 计算 CRM 读取负责人范围：owner/admin 可使用请求筛选，其他租户角色只能使用当前登录用户编号。
     */
    private List<Long> effectiveCrmOwnerScope(Long tenantId, Long currentUserId, String roleCode,
                                              Long requestedOwnerUserId) {
        return dataScopeResolver().readableOwnerUserIds(tenantId, currentUserId, roleCode, requestedOwnerUserId);
    }

    /**
     * 根据线索池视图计算负责人范围，普通销售无论选择何种视图都只能回到本人线索范围。
     */
    private List<Long> effectiveLeadPoolOwnerScope(Long tenantId, Long currentUserId, String roleCode,
                                                   Long requestedOwnerUserId, String viewScope) {
        if ("mine".equals(viewScope)) {
            return dataScopeResolver().readableOwnerUserIds(tenantId, currentUserId, roleCode, currentUserId);
        }
        if ("unassigned".equals(viewScope)) {
            List<Long> allScope = dataScopeResolver().readableOwnerUserIds(tenantId, currentUserId, roleCode, null);
            return allScope == null ? null : new ArrayList<Long>();
        }
        return dataScopeResolver().readableOwnerUserIds(tenantId, currentUserId, roleCode, requestedOwnerUserId);
    }

    /**
     * 获取数据范围解析器，线索读路径统一通过该组件解释角色和部门结构。
     */
    private CrmDataScopeResolver dataScopeResolver() {
        return new CrmDataScopeResolver(rbacPermissionServiceProvider, tenantMemberMapperProvider,
                tenantDepartmentMapperProvider);
    }

    /**
     * 获取线索 Mapper，分页和统计入口必须真实读取线索表。
     */
    private LeadMapper requireLeadMapper() {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper == null) {
            throw new IllegalStateException("线索查询组件不可用");
        }
        return leadMapper;
    }

    /**
     * 规范化分页页码，避免前端传入 0 或负数导致分页插件行为不可控。
     */
    private long normalizePageNumber(long page) {
        return page < 1 ? 1 : page;
    }

    /**
     * 规范化分页大小，限制最大 100 条，避免单次请求拉取过多租户业务数据。
     */
    private long normalizePageSize(long pageSize) {
        if (pageSize < 1) {
            return 10;
        }
        return Math.min(pageSize, 100);
    }

    /**
     * 规范化线索状态筛选值，只允许查询系统已知状态，避免任意字段值污染查询语义。
     */
    private String normalizeLeadStatus(String value) {
        String status = optionalString(value);
        if (status == null) {
            return null;
        }
        if ("new".equals(status) || "following".equals(status) || "converted".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("线索状态只能是 new、following 或 converted");
    }

    /**
     * 规范化线索池视图，避免前端传入任意视图值影响负责人范围计算。
     */
    private String normalizeLeadViewScope(String value) {
        String scope = optionalString(value);
        if (scope == null) {
            return "team";
        }
        if ("team".equals(scope) || "mine".equals(scope) || "unassigned".equals(scope)) {
            return scope;
        }
        throw new IllegalArgumentException("线索视图只能是 team、mine 或 unassigned");
    }

    /**
     * 规范化跟进风险筛选，当前只开放未跟进和逾期未跟进两个销售常用范围。
     */
    private String normalizeLeadFollowScope(String value) {
        String scope = optionalString(value);
        if (scope == null) {
            return null;
        }
        if ("unfollowed".equals(scope) || "overdue".equals(scope)) {
            return scope;
        }
        throw new IllegalArgumentException("线索跟进筛选只能是 unfollowed 或 overdue");
    }

    /**
     * 规范化重复识别规则，未选择时沿用名称、电话、邮箱三类默认检测，选择后只返回对应规则。
     */
    private List<String> normalizeDuplicateRules(String rule) {
        List<String> supportedTypes = supportedDuplicateTypes();
        if ("all".equals(rule)) {
            return new ArrayList<>(supportedTypes.subList(0, 3));
        }
        if (supportedTypes.contains(rule)) {
            return Arrays.asList(rule);
        }
        throw new IllegalArgumentException("重复识别规则不支持");
    }

    /**
     * 规范化前端选择的重复识别规则名称，空值表示沿用旧版全部基础规则。
     */
    private String normalizeSelectedDuplicateRuleName(String value) {
        String rule = optionalString(value);
        return rule == null ? "all" : rule;
    }

    /**
     * 返回后端支持的重复识别规则，前端据此展示可选的单字段和组合字段策略。
     */
    private List<String> supportedDuplicateTypes() {
        return Arrays.asList("name", "phone", "email", "name_phone", "name_email", "name_phone_email");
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
     * 按重复比较口径清洗邮箱，读取历史数据时只做小写归一，避免脏数据影响整个列表。
     */
    private String normalizeLeadEmailForCompare(Object value) {
        String email = optionalString(value);
        return email == null ? null : email.toLowerCase();
    }

    /**
     * 读取可选日期，线索创建时间筛选允许为空但格式必须稳定。
     */
    private LocalDate optionalLocalDate(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(message);
        }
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
