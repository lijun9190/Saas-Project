package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.LeadQueueMapper;
import com.aicode.saas.module.crm.mapper.QueueMemberMapper;
import com.aicode.saas.module.crm.mapper.SalesRegionMapper;
import com.aicode.saas.module.crm.model.LeadQueue;
import com.aicode.saas.module.crm.model.QueueMember;
import com.aicode.saas.module.crm.model.SalesRegion;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户分配配置服务，聚合销售区域、线索队列、队列成员和规则影响预览供配置页展示。
 */
@Service
public class TenantAssignmentConfigService {
    private static final String DEFAULT_OBJECT_SCOPE = "lead";

    private final ObjectProvider<SalesRegionMapper> salesRegionMapperProvider;
    private final ObjectProvider<LeadQueueMapper> leadQueueMapperProvider;
    private final ObjectProvider<QueueMemberMapper> queueMemberMapperProvider;
    private final TenantAssignmentRuleService assignmentRuleService;

    /**
     * 注入区域、队列、成员和规则预览依赖，所有配置读取都必须绑定当前租户。
     */
    public TenantAssignmentConfigService(ObjectProvider<SalesRegionMapper> salesRegionMapperProvider,
                                         ObjectProvider<LeadQueueMapper> leadQueueMapperProvider,
                                         ObjectProvider<QueueMemberMapper> queueMemberMapperProvider,
                                         TenantAssignmentRuleService assignmentRuleService) {
        this.salesRegionMapperProvider = salesRegionMapperProvider;
        this.leadQueueMapperProvider = leadQueueMapperProvider;
        this.queueMemberMapperProvider = queueMemberMapperProvider;
        this.assignmentRuleService = assignmentRuleService;
    }

    /**
     * 查询分配配置总览，前端只提交筛选条件，租户边界由控制器从登录态传入。
     */
    public Map<String, Object> assignmentConfigOverview(Long tenantId, String objectScope, Long queueId) {
        String normalizedScope = normalizeScope(objectScope);
        List<SalesRegion> regionModels = salesRegions(tenantId);
        Map<Long, Map<String, Object>> regionRowsById = new LinkedHashMap<>();
        List<Map<String, Object>> regions = new ArrayList<>();
        for (SalesRegion region : regionModels) {
            Map<String, Object> row = regionRow(region);
            regions.add(row);
            regionRowsById.put(region.getId(), row);
        }

        List<LeadQueue> queueModels = leadQueues(tenantId);
        List<Map<String, Object>> queues = new ArrayList<>();
        for (LeadQueue queue : queueModels) {
            if (sameScope(normalizedScope, queue.getObjectScope())) {
                queues.add(queueRow(queue, regionRowsById.get(queue.getRegionId())));
            }
        }

        List<Map<String, Object>> members = new ArrayList<>();
        for (QueueMember member : queueMembers(tenantId)) {
            if (queueId == null || queueId.equals(member.getQueueId())) {
                members.add(memberRow(member));
            }
        }

        Map<String, Object> previewRequest = row("objectScope", normalizedScope, "queueId", queueId);
        Map<String, Object> rulePreview = assignmentRuleService.calculateTenantAssignmentCandidates(tenantId, previewRequest);
        Map<String, Object> ruleImpact = ruleImpact(rulePreview);

        return row(
                "tenantId", tenantId,
                "objectScope", normalizedScope,
                "queueId", queueId,
                "regions", regions,
                "queues", queues,
                "members", members,
                "rulePreview", rulePreview,
                "ruleImpact", ruleImpact,
                "summary", summary(regions, queues, members, ruleImpact)
        );
    }

    /**
     * 读取当前租户销售区域，并对 Mapper 返回结果做二次租户过滤。
     */
    private List<SalesRegion> salesRegions(Long tenantId) {
        List<SalesRegion> rows = requireSalesRegionMapper().selectList(new QueryWrapper<SalesRegion>()
                .eq("tenant_id", tenantId)
                .orderByAsc("region_code"));
        List<SalesRegion> result = new ArrayList<>();
        for (SalesRegion row : rows) {
            if (row != null && tenantId.equals(row.getTenantId())) {
                result.add(row);
            }
        }
        return result;
    }

    /**
     * 读取当前租户线索队列，按优先级排序便于配置页判断规则命中顺序。
     */
    private List<LeadQueue> leadQueues(Long tenantId) {
        List<LeadQueue> rows = requireLeadQueueMapper().selectList(new QueryWrapper<LeadQueue>()
                .eq("tenant_id", tenantId)
                .orderByAsc("priority"));
        List<LeadQueue> result = new ArrayList<>();
        for (LeadQueue row : rows) {
            if (row != null && tenantId.equals(row.getTenantId())) {
                result.add(row);
            }
        }
        return result;
    }

    /**
     * 读取当前租户队列成员容量配置，容量和负载用于解释分配规则影响。
     */
    private List<QueueMember> queueMembers(Long tenantId) {
        List<QueueMember> rows = requireQueueMemberMapper().selectList(new QueryWrapper<QueueMember>()
                .eq("tenant_id", tenantId)
                .orderByAsc("queue_id"));
        List<QueueMember> result = new ArrayList<>();
        for (QueueMember row : rows) {
            if (row != null && tenantId.equals(row.getTenantId())) {
                result.add(row);
            }
        }
        return result;
    }

    /**
     * 转换销售区域展示行，保留负责人、状态和备注便于管理员排查队列归属。
     */
    private Map<String, Object> regionRow(SalesRegion region) {
        return row(
                "id", region.getId(),
                "regionCode", region.getRegionCode(),
                "regionName", region.getRegionName(),
                "ownerUserId", region.getOwnerUserId(),
                "status", region.getStatus(),
                "remark", region.getRemark()
        );
    }

    /**
     * 转换线索队列展示行，将区域名称冗余给前端，减少页面二次拼装复杂度。
     */
    private Map<String, Object> queueRow(LeadQueue queue, Map<String, Object> region) {
        return row(
                "id", queue.getId(),
                "queueCode", queue.getQueueCode(),
                "queueName", queue.getQueueName(),
                "regionId", queue.getRegionId(),
                "regionName", region == null ? null : region.get("regionName"),
                "objectScope", queue.getObjectScope(),
                "priority", queue.getPriority(),
                "defaultCapacity", queue.getDefaultCapacity(),
                "claimLimit", queue.getClaimLimit(),
                "status", queue.getStatus(),
                "remark", queue.getRemark()
        );
    }

    /**
     * 转换队列成员展示行，容量、当前负载和轮询权重是自动分配解释的核心字段。
     */
    private Map<String, Object> memberRow(QueueMember member) {
        return row(
                "id", member.getId(),
                "queueId", member.getQueueId(),
                "memberUserId", member.getMemberUserId(),
                "capacity", member.getCapacity(),
                "currentLoad", member.getCurrentLoad(),
                "roundRobinWeight", member.getRoundRobinWeight(),
                "status", member.getStatus()
        );
    }

    /**
     * 汇总候选和排除数量，供页面用稳定字段展示规则影响范围。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> ruleImpact(Map<String, Object> rulePreview) {
        List<Map<String, Object>> candidates = rulePreview == null ? new ArrayList<Map<String, Object>>()
                : (List<Map<String, Object>>) rulePreview.get("candidates");
        List<Map<String, Object>> excluded = rulePreview == null ? new ArrayList<Map<String, Object>>()
                : (List<Map<String, Object>>) rulePreview.get("excludedCandidates");
        if (candidates == null) {
            candidates = new ArrayList<>();
        }
        if (excluded == null) {
            excluded = new ArrayList<>();
        }
        return row(
                "eligibleCount", candidates.size(),
                "excludedCount", excluded.size(),
                "eligibleMembers", candidates,
                "excludedMembers", excluded
        );
    }

    /**
     * 计算配置页顶部摘要，帮助管理员快速判断启用配置和候选容量是否异常。
     */
    private Map<String, Object> summary(List<Map<String, Object>> regions, List<Map<String, Object>> queues,
                                        List<Map<String, Object>> members, Map<String, Object> ruleImpact) {
        return row(
                "regionCount", regions.size(),
                "activeRegionCount", activeCount(regions),
                "queueCount", queues.size(),
                "activeQueueCount", activeCount(queues),
                "memberCount", members.size(),
                "activeMemberCount", activeCount(members),
                "eligibleCount", ruleImpact.get("eligibleCount"),
                "excludedCount", ruleImpact.get("excludedCount")
        );
    }

    /**
     * 统计启用行数量，统一使用 active 状态约定。
     */
    private int activeCount(List<Map<String, Object>> rows) {
        int count = 0;
        for (Map<String, Object> row : rows) {
            if ("active".equals(row.get("status"))) {
                count++;
            }
        }
        return count;
    }

    private boolean sameScope(String expected, String actual) {
        String normalized = actual == null || actual.trim().isEmpty() ? DEFAULT_OBJECT_SCOPE : actual.trim();
        return expected.equals(normalized);
    }

    private String normalizeScope(String objectScope) {
        return objectScope == null || objectScope.trim().isEmpty() ? DEFAULT_OBJECT_SCOPE : objectScope.trim();
    }

    private SalesRegionMapper requireSalesRegionMapper() {
        SalesRegionMapper mapper = salesRegionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("销售区域组件不可用");
        }
        return mapper;
    }

    private LeadQueueMapper requireLeadQueueMapper() {
        LeadQueueMapper mapper = leadQueueMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("线索队列组件不可用");
        }
        return mapper;
    }

    private QueueMemberMapper requireQueueMemberMapper() {
        QueueMemberMapper mapper = queueMemberMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("队列成员组件不可用");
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
