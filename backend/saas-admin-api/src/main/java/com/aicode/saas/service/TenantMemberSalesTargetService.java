package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.MemberSalesTargetMapper;
import com.aicode.saas.module.crm.model.MemberSalesTarget;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户成员销售目标服务，负责成员月度、季度和年度目标的查询、保存、权限校验和租户审计。
 */
@Service
public class TenantMemberSalesTargetService {
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<MemberSalesTargetMapper> memberSalesTargetMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private MemberSalesTargetMapper memberSalesTargetMapper;

    /**
     * 注入成员 Mapper、目标 Mapper 和审计 Mapper，成员目标读写必须绑定当前租户边界。
     */
    @Autowired
    public TenantMemberSalesTargetService(ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                          ObjectProvider<MemberSalesTargetMapper> memberSalesTargetMapperProvider,
                                          ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.memberSalesTargetMapperProvider = memberSalesTargetMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 提供旧控制台门面手动构造入口，兼容门面中按字段注入的成员销售目标 Mapper。
     */
    public TenantMemberSalesTargetService(ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                          MemberSalesTargetMapper memberSalesTargetMapper,
                                          ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this(tenantMemberMapperProvider, (ObjectProvider<MemberSalesTargetMapper>) null, auditLogMapperProvider);
        this.memberSalesTargetMapper = memberSalesTargetMapper;
    }

    /**
     * 查询当前租户成员月度销售目标，主管读取团队 active 成员，普通成员只读取本人目标。
     */
    public List<Map<String, Object>> tenantMemberSalesTargets(Long tenantId, Long currentUserId,
                                                              String roleCode, String targetMonth) {
        return tenantMemberSalesTargets(tenantId, currentUserId, roleCode, "month", targetMonth);
    }

    /**
     * 查询当前租户成员周期销售目标，主管读取团队 active 成员，普通成员只读取本人目标。
     */
    public List<Map<String, Object>> tenantMemberSalesTargets(Long tenantId, Long currentUserId,
                                                              String roleCode, String targetPeriodType,
                                                              String targetPeriodKey) {
        String normalizedType = normalizeTargetPeriodType(targetPeriodType);
        String normalizedKey = normalizeTargetPeriodKey(normalizedType, targetPeriodKey);
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        Map<Long, TenantMember> activeMembers = activeTenantMembersByUserId(tenantId, ownerScope);
        Map<Long, MemberSalesTarget> targets = memberSalesTargetsByOwner(tenantId, normalizedType, normalizedKey, ownerScope);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Long ownerUserId : activeMembers.keySet()) {
            MemberSalesTarget target = targets.get(ownerUserId);
            rows.add(memberSalesTargetRow(target == null
                    ? new MemberSalesTarget(null, tenantId, ownerUserId, normalizedType, normalizedKey, 0L, null)
                    : target));
        }
        return rows;
    }

    /**
     * 保存当前租户成员月度销售目标，目标成员必须是当前租户 active 成员且普通成员只能保存本人。
     */
    public List<Map<String, Object>> saveTenantMemberSalesTargets(Long tenantId, Long actorUserId,
                                                                  String roleCode, String targetMonth,
                                                                  List<Map<String, Object>> targetRows) {
        return saveTenantMemberSalesTargets(tenantId, actorUserId, roleCode, "month", targetMonth, targetRows);
    }

    /**
     * 保存当前租户成员周期销售目标，目标成员必须是当前租户 active 成员且普通成员只能保存本人。
     */
    public List<Map<String, Object>> saveTenantMemberSalesTargets(Long tenantId, Long actorUserId,
                                                                  String roleCode, String targetPeriodType,
                                                                  String targetPeriodKey,
                                                                  List<Map<String, Object>> targetRows) {
        MemberSalesTargetMapper mapper = requireMemberSalesTargetMapper();
        String normalizedType = normalizeTargetPeriodType(targetPeriodType);
        String normalizedKey = normalizeTargetPeriodKey(normalizedType, targetPeriodKey);
        if (targetRows == null || targetRows.isEmpty()) {
            throw new IllegalArgumentException("成员销售目标不能为空");
        }
        Map<Long, TenantMember> activeMembers = activeTenantMembersByUserId(tenantId, null);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> targetRow : targetRows) {
            Long ownerUserId = optionalLongValue(targetRow == null ? null : targetRow.get("ownerUserId"), null);
            if (ownerUserId == null) {
                throw new IllegalArgumentException("目标成员不能为空");
            }
            if (!canReadAllCrm(roleCode) && !ownerUserId.equals(actorUserId)) {
                throw new IllegalArgumentException("普通成员只能配置自己的销售目标");
            }
            if (!activeMembers.containsKey(ownerUserId)) {
                throw new IllegalArgumentException("目标成员必须是当前企业可用成员");
            }
            Long targetAmountCent = normalizeMemberSalesTargetAmountCent(
                    targetRow == null ? null : targetRow.get("targetAmountCent"));
            MemberSalesTarget target = mapper.selectOne(memberSalesTargetQuery(tenantId, ownerUserId,
                    normalizedType, normalizedKey));
            if (target == null) {
                target = new MemberSalesTarget(null, tenantId, ownerUserId, normalizedType, normalizedKey,
                        targetAmountCent, actorUserId);
                mapper.insert(target);
            } else {
                target.updateTarget(targetAmountCent, actorUserId);
                updateTenantMemberSalesTargetWithinTenant(mapper, tenantId, target);
            }
            writeTenantAuditLog(tenantId, actorUserId, "member_sales_target.updated",
                    "更新成员销售目标，成员=" + ownerUserId + "，周期=" + normalizedType + ":" + normalizedKey
                            + "，目标=" + targetAmountCent);
            rows.add(memberSalesTargetRow(target));
        }
        return rows;
    }

    /**
     * 查询指定月份的成员目标，按成员编号索引用于工作台统计和目标维护列表复用。
     */
    public Map<Long, MemberSalesTarget> memberSalesTargetsByOwner(Long tenantId, String targetMonth, Long ownerScope) {
        return memberSalesTargetsByOwner(tenantId, "month", targetMonth, ownerScope);
    }

    /**
     * 查询指定周期的成员目标，按成员编号索引用于工作台统计和目标维护列表复用。
     */
    public Map<Long, MemberSalesTarget> memberSalesTargetsByOwner(Long tenantId, String targetPeriodType,
                                                                  String targetPeriodKey, Long ownerScope) {
        String normalizedType = normalizeTargetPeriodType(targetPeriodType);
        String normalizedKey = normalizeTargetPeriodKey(normalizedType, targetPeriodKey);
        Map<Long, MemberSalesTarget> targets = new HashMap<>();
        MemberSalesTargetMapper mapper = memberSalesTargetMapper();
        if (mapper == null) {
            return targets;
        }
        QueryWrapper<MemberSalesTarget> query = tenantScope(tenantId).memberSalesTargetQuery()
                .eq("target_month", normalizedKey)
                .eq("target_period_type", normalizedType)
                .eq("target_period_key", normalizedKey);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        List<MemberSalesTarget> rows = mapper.selectList(query);
        if (rows == null) {
            return targets;
        }
        for (MemberSalesTarget target : rows) {
            if (target != null && tenantId.equals(target.getTenantId())
                    && normalizedType.equals(target.getTargetPeriodType())
                    && normalizedKey.equals(target.getTargetPeriodKey())) {
                targets.put(target.getOwnerUserId(), target);
            }
        }
        return targets;
    }

    /**
     * 读取成员目标金额，历史空值按 0 处理，避免旧数据影响工作台加载。
     */
    public long safeTargetAmountCent(MemberSalesTarget target) {
        return target == null || target.getTargetAmountCent() == null ? 0L : target.getTargetAmountCent();
    }

    /**
     * 查询当前租户 active 成员，ownerScope 非空时只保留指定成员以复用普通成员视图。
     */
    private Map<Long, TenantMember> activeTenantMembersByUserId(Long tenantId, Long ownerScope) {
        TenantMemberMapper mapper = requireTenantMemberMapper();
        List<TenantMember> members = mapper.selectList(tenantScope(tenantId).tenantMemberQuery()
                .eq("status", "active")
                .orderByAsc("user_id"));
        Map<Long, TenantMember> rows = new LinkedHashMap<>();
        if (members == null) {
            return rows;
        }
        for (TenantMember member : members) {
            if (member == null || !tenantId.equals(member.getTenantId()) || !"active".equals(member.getStatus())) {
                continue;
            }
            if (ownerScope != null && !ownerScope.equals(member.getUserId())) {
                continue;
            }
            rows.put(member.getUserId(), member);
        }
        return rows;
    }

    /**
     * 获取成员 Mapper，目标维护必须基于当前租户成员关系校验目标成员是否可用。
     */
    private TenantMemberMapper requireTenantMemberMapper() {
        TenantMemberMapper mapper = tenantMemberMapperProvider == null ? null : tenantMemberMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("成员查询组件不可用");
        }
        return mapper;
    }

    /**
     * 获取成员销售目标 Mapper，个人目标必须真实落库后才能进入工作台达成率统计。
     */
    private MemberSalesTargetMapper requireMemberSalesTargetMapper() {
        MemberSalesTargetMapper mapper = memberSalesTargetMapper();
        if (mapper == null) {
            throw new IllegalStateException("成员销售目标组件不可用");
        }
        return mapper;
    }

    /**
     * 获取可选成员销售目标 Mapper，组件缺失时工作台个人目标读取回落为空映射。
     */
    private MemberSalesTargetMapper memberSalesTargetMapper() {
        if (memberSalesTargetMapper != null) {
            return memberSalesTargetMapper;
        }
        return memberSalesTargetMapperProvider == null ? null : memberSalesTargetMapperProvider.getIfAvailable();
    }

    /**
     * 按当前租户、成员和月份更新成员销售目标，避免目标保存退化为只按主键写入。
     */
    private void updateTenantMemberSalesTargetWithinTenant(MemberSalesTargetMapper mapper,
                                                           Long tenantId,
                                                           MemberSalesTarget target) {
        mapper.update(target, memberSalesTargetQuery(tenantId, target.getOwnerUserId(),
                target.getTargetPeriodType(), target.getTargetPeriodKey()));
    }

    /**
     * 构造成员目标唯一查询条件，保存接口必须以租户、成员和月份定位单条目标。
     */
    private QueryWrapper<MemberSalesTarget> memberSalesTargetQuery(Long tenantId, Long ownerUserId, String targetMonth) {
        return memberSalesTargetQuery(tenantId, ownerUserId, "month", targetMonth);
    }

    /**
     * 构造成员目标唯一查询条件，保存接口必须以租户、成员、周期类型和周期键定位单条目标。
     */
    private QueryWrapper<MemberSalesTarget> memberSalesTargetQuery(Long tenantId, Long ownerUserId,
                                                                  String targetPeriodType, String targetPeriodKey) {
        return tenantScope(tenantId).memberSalesTargetQuery()
                .eq("owner_user_id", ownerUserId)
                .eq("target_month", targetPeriodKey)
                .eq("target_period_type", targetPeriodType)
                .eq("target_period_key", targetPeriodKey);
    }

    /**
     * 将成员目标转换为接口字段，避免前端接触内部唯一键和 SQL 细节。
     */
    private Map<String, Object> memberSalesTargetRow(MemberSalesTarget target) {
        return row(
                "tenantId", target.getTenantId(),
                "ownerUserId", target.getOwnerUserId(),
                "targetMonth", target.getTargetMonth(),
                "targetPeriodType", target.getTargetPeriodType(),
                "targetPeriodKey", target.getTargetPeriodKey(),
                "targetAmountCent", target.getTargetAmountCent(),
                "updatedBy", target.getUpdatedBy(),
                "updatedAt", target.getUpdatedAt()
        );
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
     * 规范化成员销售目标金额，0 表示该成员当月暂不启用个人目标。
     */
    private Long normalizeMemberSalesTargetAmountCent(Object value) {
        Long amount = optionalLongValue(value, 0L);
        if (amount < 0) {
            throw new IllegalArgumentException("成员销售目标不能小于 0");
        }
        return amount;
    }

    /**
     * 规范化目标月份，空值默认当前月，显式值必须使用 yyyy-MM 以便唯一键稳定。
     */
    private String normalizeTargetMonth(Object value) {
        String month = optionalString(value);
        if (month == null) {
            return YearMonth.now().toString();
        }
        try {
            return YearMonth.parse(month).toString();
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("目标月份格式必须是 yyyy-MM");
        }
    }

    /**
     * 规范化目标周期类型，仅允许月、季、年三种口径，避免前端传入任意维度污染目标表。
     */
    private String normalizeTargetPeriodType(Object value) {
        String type = optionalString(value);
        if (type == null) {
            return "month";
        }
        if ("month".equals(type) || "quarter".equals(type) || "year".equals(type)) {
            return type;
        }
        throw new IllegalArgumentException("目标周期类型仅支持 month、quarter、year");
    }

    /**
     * 规范化目标周期键，月度使用 yyyy-MM，季度使用 yyyy-Qn，年度使用 yyyy。
     */
    private String normalizeTargetPeriodKey(String targetPeriodType, Object value) {
        String key = optionalString(value);
        if ("month".equals(targetPeriodType)) {
            return normalizeTargetMonth(key);
        }
        if ("quarter".equals(targetPeriodType)) {
            if (key == null) {
                YearMonth now = YearMonth.now();
                return now.getYear() + "-Q" + ((now.getMonthValue() - 1) / 3 + 1);
            }
            if (key.matches("\\d{4}-Q[1-4]")) {
                return key;
            }
            throw new IllegalArgumentException("目标季度格式必须是 yyyy-Qn");
        }
        if (key == null) {
            return String.valueOf(YearMonth.now().getYear());
        }
        if (key.matches("\\d{4}")) {
            return key;
        }
        throw new IllegalArgumentException("目标年度格式必须是 yyyy");
    }

    /**
     * 写入租户侧关键动作审计日志，Mapper 缺失时保持静默兼容无数据库测试场景。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 创建当前租户的查询工厂，目标读写入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 读取可选数字参数，未传值时使用服务端默认值，兼容 JSON 数字和字符串数字。
     */
    private Long optionalLongValue(Object value, Long defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        return longValue(value, "编号格式无效");
    }

    /**
     * 读取长整型参数，错误时返回稳定业务提示，避免数字解析异常直接暴露给前端。
     */
    private Long longValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取可选文本，空白字符串按未配置处理。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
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
