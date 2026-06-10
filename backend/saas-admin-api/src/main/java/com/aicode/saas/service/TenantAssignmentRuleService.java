package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.LeadQueueMapper;
import com.aicode.saas.module.crm.mapper.QueueMemberMapper;
import com.aicode.saas.module.crm.mapper.SalesRegionMapper;
import com.aicode.saas.module.crm.model.LeadQueue;
import com.aicode.saas.module.crm.model.QueueMember;
import com.aicode.saas.module.crm.model.SalesRegion;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户分配规则服务，基于区域、队列和成员容量计算可解释候选负责人，不直接执行真实分配。
 */
@Service
public class TenantAssignmentRuleService {
    private static final String DEFAULT_OBJECT_SCOPE = "lead";

    private final ObjectProvider<SalesRegionMapper> salesRegionMapperProvider;
    private final ObjectProvider<LeadQueueMapper> leadQueueMapperProvider;
    private final ObjectProvider<QueueMemberMapper> queueMemberMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;

    /**
     * 注入分配规则计算所需 Mapper，候选计算必须同时绑定租户规则和当前成员状态。
     */
    public TenantAssignmentRuleService(ObjectProvider<SalesRegionMapper> salesRegionMapperProvider,
                                       ObjectProvider<LeadQueueMapper> leadQueueMapperProvider,
                                       ObjectProvider<QueueMemberMapper> queueMemberMapperProvider,
                                       ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider) {
        this.salesRegionMapperProvider = salesRegionMapperProvider;
        this.leadQueueMapperProvider = leadQueueMapperProvider;
        this.queueMemberMapperProvider = queueMemberMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
    }

    /**
     * 计算当前租户的分配候选人，保留来源、行业、客户等级和线索状态作为后续规则条件入口。
     */
    public Map<String, Object> calculateTenantAssignmentCandidates(Long tenantId, Map<String, Object> body) {
        String objectScope = stringValue(body, "objectScope", DEFAULT_OBJECT_SCOPE);
        Long requestedQueueId = optionalLongValue(body == null ? null : body.get("queueId"));
        Map<Long, SalesRegion> regions = salesRegionMap(tenantId);
        Map<Long, LeadQueue> queues = leadQueueMap(tenantId);
        List<QueueMember> queueMembers = queueMembers(tenantId);
        Map<Long, TenantMember> activeMembers = activeTenantMemberMap(tenantId);

        List<Map<String, Object>> candidates = new ArrayList<>();
        List<Map<String, Object>> excludedCandidates = new ArrayList<>();
        for (QueueMember queueMember : queueMembers) {
            LeadQueue queue = queues.get(queueMember.getQueueId());
            SalesRegion region = queue == null || queue.getRegionId() == null ? null : regions.get(queue.getRegionId());
            String excludeReason = excludeReason(objectScope, requestedQueueId, queue, region, queueMember, activeMembers);
            Map<String, Object> row = candidateRow(queue, region, queueMember, excludeReason);
            if (excludeReason == null) {
                candidates.add(row);
            } else {
                excludedCandidates.add(row);
            }
        }
        candidates.sort(candidateComparator());

        return row(
                "tenantId", tenantId,
                "objectScope", objectScope,
                "queueId", requestedQueueId,
                "conditions", conditionRow(body, objectScope),
                "candidates", candidates,
                "excludedCandidates", excludedCandidates
        );
    }

    /**
     * 生成候选排除原因，判断顺序按规则对象到成员可用性逐层收敛，便于前端解释。
     */
    private String excludeReason(String objectScope, Long requestedQueueId, LeadQueue queue, SalesRegion region,
                                 QueueMember queueMember, Map<Long, TenantMember> activeMembers) {
        if (queue == null) {
            return "队列不存在";
        }
        if (requestedQueueId != null && !requestedQueueId.equals(queue.getId())) {
            return "请求队列不匹配";
        }
        if (!sameText(objectScope, queue.getObjectScope())) {
            return "适用对象不匹配";
        }
        if (!"active".equals(queue.getStatus())) {
            return "队列已停用";
        }
        if (queue.getRegionId() != null && region == null) {
            return "销售区域不存在";
        }
        if (region != null && !"active".equals(region.getStatus())) {
            return "销售区域已停用";
        }
        if (!"active".equals(queueMember.getStatus())) {
            return "队列成员已停用";
        }
        if (currentLoad(queueMember) >= capacity(queueMember)) {
            return "成员容量已满";
        }
        if (!activeMembers.containsKey(queueMember.getMemberUserId())) {
            return "成员不属于当前企业或已停用";
        }
        return null;
    }

    /**
     * 构造候选和排除行，保持字段包含队列、区域、容量、负载和解释信息。
     */
    private Map<String, Object> candidateRow(LeadQueue queue, SalesRegion region, QueueMember member,
                                             String excludeReason) {
        Map<String, Object> data = row(
                "queueId", member.getQueueId(),
                "memberUserId", member.getMemberUserId(),
                "capacity", capacity(member),
                "currentLoad", currentLoad(member),
                "roundRobinWeight", roundRobinWeight(member),
                "assignmentStatus", excludeReason == null ? "eligible" : "excluded",
                "excludeReason", excludeReason
        );
        if (queue != null) {
            data.put("queueCode", queue.getQueueCode());
            data.put("queueName", queue.getQueueName());
            data.put("queuePriority", priority(queue));
            data.put("claimLimit", queue.getClaimLimit() == null ? 20 : queue.getClaimLimit());
            data.put("objectScope", queue.getObjectScope());
            data.put("regionId", queue.getRegionId());
        }
        if (region != null) {
            data.put("regionCode", region.getRegionCode());
            data.put("regionName", region.getRegionName());
        }
        return data;
    }

    /**
     * 候选排序先看队列优先级，再看轮询权重、当前负载和成员编号，保证同一规则快照下结果稳定。
     */
    private Comparator<Map<String, Object>> candidateComparator() {
        return Comparator
                .comparingInt((Map<String, Object> row) -> intRowValue(row, "queuePriority", 100))
                .thenComparing((left, right) -> Integer.compare(
                        intRowValue(right, "roundRobinWeight", 1),
                        intRowValue(left, "roundRobinWeight", 1)))
                .thenComparingInt(row -> intRowValue(row, "currentLoad", 0))
                .thenComparingLong(row -> longRowValue(row, "memberUserId", Long.MAX_VALUE));
    }

    /**
     * 读取销售区域并按当前租户二次过滤，避免异常 Mapper 或测试桩返回跨租户数据。
     */
    private Map<Long, SalesRegion> salesRegionMap(Long tenantId) {
        List<SalesRegion> regions = requireSalesRegionMapper().selectList(salesRegionQuery(tenantId));
        Map<Long, SalesRegion> result = new LinkedHashMap<>();
        for (SalesRegion region : regions) {
            if (region != null && tenantId.equals(region.getTenantId())) {
                result.put(region.getId(), region);
            }
        }
        return result;
    }

    /**
     * 读取线索队列并按当前租户二次过滤，后续候选计算只使用当前租户队列。
     */
    private Map<Long, LeadQueue> leadQueueMap(Long tenantId) {
        List<LeadQueue> queues = requireLeadQueueMapper().selectList(leadQueueQuery(tenantId).orderByAsc("priority"));
        Map<Long, LeadQueue> result = new LinkedHashMap<>();
        for (LeadQueue queue : queues) {
            if (queue != null && tenantId.equals(queue.getTenantId())) {
                result.put(queue.getId(), queue);
            }
        }
        return result;
    }

    /**
     * 读取队列成员容量配置并按当前租户二次过滤，避免跨租户成员进入候选池。
     */
    private List<QueueMember> queueMembers(Long tenantId) {
        List<QueueMember> members = requireQueueMemberMapper().selectList(queueMemberQuery(tenantId).orderByAsc("queue_id"));
        List<QueueMember> result = new ArrayList<>();
        for (QueueMember member : members) {
            if (member != null && tenantId.equals(member.getTenantId())) {
                result.add(member);
            }
        }
        return result;
    }

    /**
     * 读取当前租户启用成员，停用或跨租户成员不允许成为候选负责人。
     */
    private Map<Long, TenantMember> activeTenantMemberMap(Long tenantId) {
        List<TenantMember> members = requireTenantMemberMapper().selectList(tenantMemberQuery(tenantId).eq("status", "active"));
        Map<Long, TenantMember> result = new LinkedHashMap<>();
        for (TenantMember member : members) {
            if (member != null && tenantId.equals(member.getTenantId()) && "active".equals(member.getStatus())) {
                result.put(member.getUserId(), member);
            }
        }
        return result;
    }

    /**
     * 输出规则条件快照，本轮只预留条件入口，不执行来源、行业、等级或状态匹配。
     */
    private Map<String, Object> conditionRow(Map<String, Object> body, String objectScope) {
        return row(
                "objectScope", objectScope,
                "source", stringValue(body, "source", null),
                "industry", stringValue(body, "industry", null),
                "customerLevel", stringValue(body, "customerLevel", null),
                "leadStatus", stringValue(body, "leadStatus", null)
        );
    }

    /**
     * 构造基础租户查询条件，租户编号来自服务端上下文而非前端请求体。
     */
    private QueryWrapper<SalesRegion> salesRegionQuery(Long tenantId) {
        return new QueryWrapper<SalesRegion>().eq("tenant_id", tenantId);
    }

    /**
     * 创建线索队列查询条件，默认绑定当前租户，避免跨企业读取队列规则。
     */
    private QueryWrapper<LeadQueue> leadQueueQuery(Long tenantId) {
        return new QueryWrapper<LeadQueue>().eq("tenant_id", tenantId);
    }

    /**
     * 创建队列成员查询条件，默认绑定当前租户，避免跨企业读取成员容量。
     */
    private QueryWrapper<QueueMember> queueMemberQuery(Long tenantId) {
        return new QueryWrapper<QueueMember>().eq("tenant_id", tenantId);
    }

    /**
     * 创建租户成员查询条件，默认绑定当前租户，负责人候选只来自当前企业。
     */
    private QueryWrapper<TenantMember> tenantMemberQuery(Long tenantId) {
        return new QueryWrapper<TenantMember>().eq("tenant_id", tenantId);
    }

    /**
     * 读取销售区域 Mapper，规则计算缺少区域表时应明确失败。
     */
    private SalesRegionMapper requireSalesRegionMapper() {
        SalesRegionMapper mapper = salesRegionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("销售区域组件不可用");
        }
        return mapper;
    }

    /**
     * 读取线索队列 Mapper，规则计算缺少队列表时应明确失败。
     */
    private LeadQueueMapper requireLeadQueueMapper() {
        LeadQueueMapper mapper = leadQueueMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("线索队列组件不可用");
        }
        return mapper;
    }

    /**
     * 读取队列成员 Mapper，容量和轮询权重必须来自可信后端配置。
     */
    private QueueMemberMapper requireQueueMemberMapper() {
        QueueMemberMapper mapper = queueMemberMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("队列成员组件不可用");
        }
        return mapper;
    }

    /**
     * 读取租户成员 Mapper，候选负责人必须仍是当前租户启用成员。
     */
    private TenantMemberMapper requireTenantMemberMapper() {
        TenantMemberMapper mapper = tenantMemberMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户成员组件不可用");
        }
        return mapper;
    }

    /**
     * 读取请求体中的字符串条件，空值回退默认值并忽略前端传入的 tenantId。
     */
    private String stringValue(Map<String, Object> body, String key, String defaultValue) {
        if (body == null || body.get(key) == null || String.valueOf(body.get(key)).trim().isEmpty()) {
            return defaultValue;
        }
        return String.valueOf(body.get(key)).trim();
    }

    /**
     * 读取可选数字参数，队列过滤为空时表示不限制具体队列。
     */
    private Long optionalLongValue(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("队列编号格式无效");
        }
    }

    /**
     * 判断文本条件是否一致，队列对象范围为空时默认视为线索队列。
     */
    private boolean sameText(String expected, String actual) {
        String normalizedActual = actual == null || actual.trim().isEmpty() ? DEFAULT_OBJECT_SCOPE : actual.trim();
        return expected == null ? normalizedActual == null : expected.equals(normalizedActual);
    }

    /**
     * 读取队列优先级，空值回退到平台默认优先级。
     */
    private int priority(LeadQueue queue) {
        return queue.getPriority() == null ? 100 : queue.getPriority();
    }

    /**
     * 读取成员容量，空值或异常值回退为 0，避免无效配置进入可用候选。
     */
    private int capacity(QueueMember member) {
        return member.getCapacity() == null ? 0 : member.getCapacity();
    }

    /**
     * 读取当前负载，空值按 0 处理，后续真实分配会在写入流程中重新校验容量。
     */
    private int currentLoad(QueueMember member) {
        return member.getCurrentLoad() == null ? 0 : member.getCurrentLoad();
    }

    /**
     * 读取轮询权重，空值回退到 1，避免排序结果不稳定。
     */
    private int roundRobinWeight(QueueMember member) {
        return member.getRoundRobinWeight() == null ? 1 : member.getRoundRobinWeight();
    }

    /**
     * 从候选行读取整数值，避免 Map 输出排序阶段出现类型转换异常。
     */
    private int intRowValue(Map<String, Object> row, String key, int defaultValue) {
        Object value = row.get(key);
        return value instanceof Number ? ((Number) value).intValue() : defaultValue;
    }

    /**
     * 从候选行读取长整型值，作为稳定排序的最后兜底。
     */
    private long longRowValue(Map<String, Object> row, String key, long defaultValue) {
        Object value = row.get(key);
        return value instanceof Number ? ((Number) value).longValue() : defaultValue;
    }

    /**
     * 按顺序构造接口返回行，保持候选计算输出字段稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
