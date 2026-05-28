package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户线索负责人负载服务，负责按当前租户成员、线索和待办聚合可分配负责人容量。
 */
@Service
public class TenantLeadOwnerLoadService {
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private FollowTaskMapper followTaskMapper;

    /**
     * 注入成员、线索、账号和跟进任务 Mapper，负载统计必须绑定当前租户数据边界。
     */
    @Autowired
    public TenantLeadOwnerLoadService(ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                      ObjectProvider<LeadMapper> leadMapperProvider,
                                      ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                      ObjectProvider<FollowTaskMapper> followTaskMapperProvider) {
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
    }

    /**
     * 提供旧控制台门面手动构造入口，兼容门面中按字段注入的跟进任务 Mapper。
     */
    public TenantLeadOwnerLoadService(ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                      ObjectProvider<LeadMapper> leadMapperProvider,
                                      ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                      FollowTaskMapper followTaskMapper) {
        this(tenantMemberMapperProvider, leadMapperProvider, userAccountMapperProvider,
                (ObjectProvider<FollowTaskMapper>) null);
        this.followTaskMapper = followTaskMapper;
    }

    /**
     * 汇总当前租户可分配成员的线索负载，并单独暴露未分配线索数量帮助主管分配线索。
     */
    public Map<String, Object> tenantLeadOwnerLoads(Long tenantId) {
        LeadMapper leadMapper = requireLeadMapper();
        TenantMemberMapper tenantMemberMapper = requireTenantMemberMapper();
        List<TenantMember> members = tenantMemberMapper.selectList(tenantScope(tenantId)
                .tenantMemberQuery()
                .orderByAsc("id"));
        List<Map<String, Object>> ownerLoads = new ArrayList<>();
        Map<Long, Map<String, Integer>> taskCountsByOwner = leadTaskPressureByOwner(tenantId);
        long assignedCount = 0L;
        for (TenantMember member : safeMembers(members)) {
            if (!"active".equals(member.getStatus())) {
                continue;
            }
            UserAccount account = loadUserAccount(member.getUserId());
            if (account != null && !"active".equals(account.getStatus())) {
                continue;
            }
            Long leadCount = leadMapper.selectCount(tenantScope(tenantId).leadQuery()
                    .eq("owner_user_id", member.getUserId()));
            long safeLeadCount = leadCount == null ? 0L : leadCount;
            assignedCount += safeLeadCount;
            Map<String, Integer> taskCounts = taskCountsByOwner.getOrDefault(member.getUserId(),
                    emptyLeadTaskPressure());
            ownerLoads.add(row(
                    "ownerUserId", member.getUserId(),
                    "ownerName", account == null ? "用户-" + member.getUserId() : account.getName(),
                    "roleCode", member.getRoleCode(),
                    "leadCount", safeLeadCount,
                    "pendingLeadTaskCount", taskCounts.get("pendingLeadTaskCount"),
                    "overdueLeadTaskCount", taskCounts.get("overdueLeadTaskCount")
            ));
        }
        Long unassignedCount = leadMapper.selectCount(tenantScope(tenantId).leadQuery().isNull("owner_user_id"));
        return row(
                "assignedCount", assignedCount,
                "unassignedCount", unassignedCount == null ? 0L : unassignedCount,
                "ownerLoads", ownerLoads
        );
    }

    /**
     * 获取成员 Mapper，线索分配负载必须基于当前租户成员关系聚合。
     */
    private TenantMemberMapper requireTenantMemberMapper() {
        TenantMemberMapper mapper = tenantMemberMapperProvider == null ? null : tenantMemberMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("成员查询组件不可用");
        }
        return mapper;
    }

    /**
     * 获取线索 Mapper，负责人负载必须读取真实线索数量而不能使用演示数据。
     */
    private LeadMapper requireLeadMapper() {
        LeadMapper mapper = leadMapperProvider == null ? null : leadMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("线索查询组件不可用");
        }
        return mapper;
    }

    /**
     * 查询用户账号基础信息，调用方只使用姓名和状态等非敏感展示字段。
     */
    private UserAccount loadUserAccount(Long userId) {
        UserAccountMapper mapper = userAccountMapperProvider == null ? null : userAccountMapperProvider.getIfAvailable();
        if (mapper == null || userId == null) {
            return null;
        }
        return mapper.selectById(userId);
    }

    /**
     * 汇总成员当前线索待办压力，只统计当前租户 lead 来源 pending 任务，避免客户任务混入线索分配容量判断。
     */
    private Map<Long, Map<String, Integer>> leadTaskPressureByOwner(Long tenantId) {
        Map<Long, Map<String, Integer>> counts = new HashMap<>();
        FollowTaskMapper mapper = followTaskMapper();
        if (mapper == null) {
            return counts;
        }
        List<FollowTask> tasks = mapper.selectList(tenantScope(tenantId).followTaskQuery()
                .eq("source_type", "lead")
                .eq("status", "pending"));
        if (tasks == null) {
            return counts;
        }
        LocalDateTime now = LocalDateTime.now();
        for (FollowTask task : tasks) {
            if (!isCurrentPendingLeadTask(task, tenantId, task.getSourceId()) || task.getOwnerUserId() == null) {
                continue;
            }
            Map<String, Integer> row = counts.computeIfAbsent(task.getOwnerUserId(),
                    key -> emptyLeadTaskPressure());
            row.put("pendingLeadTaskCount", row.get("pendingLeadTaskCount") + 1);
            if (task.getDueAt() != null && task.getDueAt().isBefore(now)) {
                row.put("overdueLeadTaskCount", row.get("overdueLeadTaskCount") + 1);
            }
        }
        return counts;
    }

    /**
     * 获取可选跟进任务 Mapper，组件缺失时只返回线索数量，不阻断分配负载视图。
     */
    private FollowTaskMapper followTaskMapper() {
        if (followTaskMapper != null) {
            return followTaskMapper;
        }
        return followTaskMapperProvider == null ? null : followTaskMapperProvider.getIfAvailable();
    }

    /**
     * 对 Mapper 返回的线索待办做业务字段防御校验，避免异常数据影响线索分配压力统计。
     */
    private boolean isCurrentPendingLeadTask(FollowTask task, Long tenantId, Long leadId) {
        return task != null
                && tenantId.equals(task.getTenantId())
                && "lead".equals(task.getSourceType())
                && leadId != null
                && leadId.equals(task.getSourceId())
                && "pending".equals(task.getStatus());
    }

    /**
     * 创建线索待办压力默认值，避免成员没有待办时前端出现空字段。
     */
    private Map<String, Integer> emptyLeadTaskPressure() {
        Map<String, Integer> data = new HashMap<>();
        data.put("pendingLeadTaskCount", 0);
        data.put("overdueLeadTaskCount", 0);
        return data;
    }

    /**
     * 规整成员列表空值，避免 Mapper 返回空集合时影响后续聚合流程。
     */
    private List<TenantMember> safeMembers(List<TenantMember> members) {
        return members == null ? new ArrayList<TenantMember>() : members;
    }

    /**
     * 创建当前租户的查询工厂，线索和待办读取入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 组装接口返回行，保持旧门面的 Map 响应结构不变。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
