package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 租户成员服务，负责成员列表、邀请、启停和角色调整等企业成员管理业务。
 */
@Service
public class TenantMemberService {
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider;
    private ObjectProvider<CommercialLimitGuardService> commercialLimitGuardServiceProvider;
    private ObjectProvider<CrmDataScopeResolver> crmDataScopeResolverProvider;
    private RuntimeModeGuard runtimeModeGuard = new RuntimeModeGuard(RuntimeModeGuard.REAL);

    /**
     * 注入成员管理所需 Mapper 和套餐权益服务，真实模式要求成员 Mapper 必须可用。
     */
    public TenantMemberService(ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                               ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                               ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                               ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider) {
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.planEntitlementServiceProvider = planEntitlementServiceProvider;
    }

    /**
     * 注入正式商用限额守卫，成员邀请入口需要返回结构化超限提示。
     */
    @Autowired(required = false)
    public void setCommercialLimitGuardServiceProvider(ObjectProvider<CommercialLimitGuardService> commercialLimitGuardServiceProvider) {
        this.commercialLimitGuardServiceProvider = commercialLimitGuardServiceProvider;
    }

    /**
     * 注入 CRM 数据范围解析器，成员选择器需要按当前角色收敛可分配负责人。
     */
    @Autowired(required = false)
    public void setCrmDataScopeResolverProvider(ObjectProvider<CrmDataScopeResolver> crmDataScopeResolverProvider) {
        this.crmDataScopeResolverProvider = crmDataScopeResolverProvider;
    }

    /**
     * 注入统一运行模式守卫，固定成员只允许显式演示模式使用。
     */
    @Autowired
    public void setRuntimeModeGuard(RuntimeModeGuard runtimeModeGuard) {
        this.runtimeModeGuard = runtimeModeGuard;
    }

    /**
     * 查询租户成员列表，优先从 tenant_member 表按当前租户读取，并补齐账号基础展示信息。
     */
    public List<Map<String, Object>> tenantMembers(Long tenantId) {
        TenantMemberMapper tenantMemberMapper = tenantMemberMapperProvider.getIfAvailable();
        if (tenantMemberMapper == null) {
            requireRealDependency(tenantMemberMapper, "租户成员数据源不可用");
            return demoTenantMembers(tenantId);
        }
        List<TenantMember> persistedMembers = tenantMemberMapper.selectList(tenantScope(tenantId).tenantMemberQuery()
                .orderByDesc("joined_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (persistedMembers == null) {
            return rows;
        }
        for (TenantMember member : persistedMembers) {
            rows.add(tenantMemberRow(member));
        }
        return rows;
    }

    /**
     * 返回显式演示模式使用的固定成员，真实空库不会进入该路径。
     */
    private List<Map<String, Object>> demoTenantMembers(Long tenantId) {
        requireDemoFallbackAllowed("真实运行模式禁止返回演示租户成员");
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("tenantId", tenantId, "name", "林一", "email", "tenant-admin@example.com",
                "roleCode", "owner", "status", "active"));
        rows.add(row("tenantId", tenantId, "name", "销售A", "email", "sales-a@example.com",
                "roleCode", "member", "status", "active"));
        return rows;
    }

    /**
     * 真实模式校验必需依赖，非 Spring 直接构造实例同样默认失败关闭。
     */
    private void requireRealDependency(Object dependency, String message) {
        runtimeModeGuard.requireDependency(dependency, message);
    }

    /**
     * 仅允许显式 demo 模式使用固定成员。
     */
    private void requireDemoFallbackAllowed(String message) {
        runtimeModeGuard.requireDemoFallbackAllowed(message);
    }

    /**
     * 查询成员选择器选项，服务端按登录态租户、成员状态和当前角色数据范围过滤。
     */
    public List<Map<String, Object>> selectableMembers(Long tenantId, Long currentUserId, String roleCode,
                                                       Map<String, Object> params) {
        TenantMemberMapper tenantMemberMapper = requireTenantMemberMapper();
        List<TenantMember> members = tenantMemberMapper.selectList(tenantScope(tenantId).tenantMemberQuery()
                .eq("status", "active")
                .orderByAsc("id"));
        Long departmentId = optionalLong(params == null ? null : params.get("departmentId"));
        String keyword = optionalString(params == null ? null : params.get("keyword"));
        int limit = limitValue(params == null ? null : params.get("limit"));
        List<Long> allowedOwnerIds = selectableOwnerUserIds(tenantId, currentUserId, roleCode);
        List<Map<String, Object>> options = new ArrayList<>();
        if (members == null) {
            return options;
        }
        for (TenantMember member : members) {
            if (!matchesSelectableMember(tenantId, departmentId, allowedOwnerIds, member)) {
                continue;
            }
            UserAccount account = loadUserAccount(member.getUserId());
            if (!matchesKeyword(member, account, keyword)) {
                continue;
            }
            options.add(tenantMemberOption(member, account));
            if (options.size() >= limit) {
                break;
            }
        }
        return options;
    }

    /**
     * 邀请已有用户加入当前租户，真实写入成员关系并记录租户审计。
     */
    public Map<String, Object> inviteTenantMember(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String email = stringValue(body.get("email"), "成员邮箱不能为空");
        String roleCode = normalizeRegularTenantRole(body.get("roleCode"));
        ensureMemberCapacity(tenantId);
        UserAccountMapper userAccountMapper = requireUserAccountMapper();
        TenantMemberMapper tenantMemberMapper = requireTenantMemberMapper();
        UserAccount account = userAccountMapper.selectOne(new QueryWrapper<UserAccount>().eq("email", email));
        if (account == null) {
            throw new IllegalArgumentException("用户账号不存在，请先完成注册");
        }
        if (!"active".equals(account.getStatus())) {
            throw new IllegalStateException("用户账号不可用");
        }
        TenantMember existingMember = tenantMemberMapper.selectOne(tenantScope(tenantId).tenantMemberQuery()
                .eq("user_id", account.getId()));
        if (existingMember != null) {
            throw new IllegalStateException("成员已在当前企业");
        }
        TenantMember member = new TenantMember(null, tenantId, account.getId(), roleCode);
        tenantMemberMapper.insert(member);
        writeTenantAuditLog(tenantId, actorUserId, "member.invited",
                "邀请成员 " + email + " 加入企业，角色为 " + roleCode);
        return tenantMemberRow(member, account);
    }

    /**
     * 更新当前租户内成员启停状态，按租户和成员编号共同限定更新范围。
     */
    public Map<String, Object> updateTenantMemberStatus(Long tenantId, Long actorUserId,
                                                        Long memberId, Map<String, Object> body) {
        String status = normalizeMemberStatus(body.get("status"));
        TenantMemberMapper tenantMemberMapper = requireTenantMemberMapper();
        TenantMember member = loadTenantMemberForUpdate(tenantMemberMapper, tenantId, memberId);
        if ("owner".equals(member.getRoleCode())) {
            throw new IllegalArgumentException("owner 状态必须通过所有者专属流程变更");
        }
        member.changeStatus(status);
        tenantMemberMapper.updateById(member);
        bumpMemberSessionVersion(member);
        writeTenantAuditLog(tenantId, actorUserId, "member.status_changed",
                "成员 " + memberId + " 状态更新为 " + status);
        return tenantMemberRow(member);
    }

    /**
     * 更新当前租户内成员角色，角色值先做白名单校验再写入成员关系。
     */
    public Map<String, Object> updateTenantMemberRole(Long tenantId, Long actorUserId,
                                                      Long memberId, Map<String, Object> body) {
        String roleCode = normalizeRegularTenantRole(body.get("roleCode"));
        TenantMemberMapper tenantMemberMapper = requireTenantMemberMapper();
        TenantMember member = loadTenantMemberForUpdate(tenantMemberMapper, tenantId, memberId);
        if ("owner".equals(member.getRoleCode())) {
            throw new IllegalArgumentException("owner 角色必须通过所有者专属流程变更");
        }
        member.changeRole(roleCode);
        tenantMemberMapper.updateById(member);
        bumpMemberSessionVersion(member);
        writeTenantAuditLog(tenantId, actorUserId, "member.role_changed",
                "成员 " + memberId + " 角色调整为 " + roleCode);
        return tenantMemberRow(member);
    }

    /**
     * 由当前启用 owner 邀请新的 owner，普通 member.manage 流程不能调用此能力。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> inviteTenantOwner(Long tenantId, Long actorUserId, Map<String, Object> body) {
        TenantMemberMapper memberMapper = requireTenantMemberMapper();
        lockAndRequireActiveOwner(memberMapper, tenantId, actorUserId);
        Map<String, Object> ownerBody = new java.util.LinkedHashMap<>(body);
        ownerBody.put("roleCode", "owner");
        String email = stringValue(ownerBody.get("email"), "成员邮箱不能为空");
        ensureMemberCapacity(tenantId);
        UserAccount account = requireUserAccountMapper().selectOne(new QueryWrapper<UserAccount>().eq("email", email));
        if (account == null) {
            throw new IllegalArgumentException("用户账号不存在，请先完成注册");
        }
        if (!"active".equals(account.getStatus())) {
            throw new IllegalStateException("用户账号不可用");
        }
        if (memberMapper.selectOne(tenantScope(tenantId).tenantMemberQuery()
                .eq("user_id", account.getId())) != null) {
            throw new IllegalStateException("成员已在当前企业");
        }
        TenantMember owner = new TenantMember(null, tenantId, account.getId(), "owner");
        memberMapper.insert(owner);
        writeTenantAuditLog(tenantId, actorUserId, "member.owner_invited",
                "邀请账号 " + email + " 成为企业 owner");
        return tenantMemberRow(owner, account);
    }

    /**
     * 由当前启用 owner 调整 owner 状态，并锁定 owner 集合保证至少保留一个启用 owner。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateTenantOwnerStatus(Long tenantId, Long actorUserId,
                                                       Long memberId, Map<String, Object> body) {
        String status = normalizeMemberStatus(body.get("status"));
        TenantMemberMapper memberMapper = requireTenantMemberMapper();
        List<TenantMember> activeOwners = lockAndRequireActiveOwner(memberMapper, tenantId, actorUserId);
        TenantMember member = loadTenantMemberForUpdate(memberMapper, tenantId, memberId);
        requireOwnerMember(member);
        if ("inactive".equals(status) && activeOwnerCount(activeOwners) <= 1) {
            throw new IllegalStateException("租户必须至少保留一个启用 owner");
        }
        member.changeStatus(status);
        memberMapper.updateById(member);
        bumpMemberSessionVersion(member);
        writeTenantAuditLog(tenantId, actorUserId, "member.owner_status_changed",
                "owner 成员 " + memberId + " 状态更新为 " + status);
        return tenantMemberRow(member);
    }

    /**
     * 由当前启用 owner 授予或降级 owner，降级前锁定 owner 集合并保护最后一个启用 owner。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateTenantOwnerRole(Long tenantId, Long actorUserId,
                                                     Long memberId, Map<String, Object> body) {
        String roleCode = normalizeTenantRole(body.get("roleCode"));
        TenantMemberMapper memberMapper = requireTenantMemberMapper();
        List<TenantMember> activeOwners = lockAndRequireActiveOwner(memberMapper, tenantId, actorUserId);
        TenantMember member = loadTenantMemberForUpdate(memberMapper, tenantId, memberId);
        if (!"active".equals(member.getStatus())) {
            throw new IllegalStateException("停用成员不能授予 owner");
        }
        if ("owner".equals(member.getRoleCode()) && !"owner".equals(roleCode)
                && activeOwnerCount(activeOwners) <= 1) {
            throw new IllegalStateException("租户必须至少保留一个启用 owner");
        }
        member.changeRole(roleCode);
        memberMapper.updateById(member);
        bumpMemberSessionVersion(member);
        writeTenantAuditLog(tenantId, actorUserId, "member.owner_role_changed",
                "成员 " + memberId + " owner 角色变更为 " + roleCode);
        return tenantMemberRow(member);
    }

    /**
     * 原子转移 owner：先提升目标成员，再降级当前 owner，事务和行锁保证并发转移不丢失 owner。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> transferTenantOwner(Long tenantId, Long actorUserId,
                                                   Long targetMemberId, Map<String, Object> body) {
        String previousOwnerRole = normalizeRegularTenantRole(body == null ? null : body.get("previousOwnerRole"));
        TenantMemberMapper memberMapper = requireTenantMemberMapper();
        TenantMember actor = lockAndRequireActiveOwner(memberMapper, tenantId, actorUserId).stream()
                .filter(owner -> actorUserId.equals(owner.getUserId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("仅当前启用 owner 可执行所有者治理"));
        TenantMember target = loadTenantMemberForUpdate(memberMapper, tenantId, targetMemberId);
        if (actor.getId().equals(target.getId())) {
            throw new IllegalArgumentException("owner 不能转移给自己");
        }
        if (!"active".equals(target.getStatus())) {
            throw new IllegalStateException("owner 只能转移给启用成员");
        }
        target.changeRole("owner");
        memberMapper.updateById(target);
        actor.changeRole(previousOwnerRole);
        memberMapper.updateById(actor);
        bumpMemberSessionVersion(target);
        bumpMemberSessionVersion(actor);
        writeTenantAuditLog(tenantId, actorUserId, "member.owner_transferred",
                "owner 转移至成员 " + targetMemberId + "，原 owner 角色变更为 " + previousOwnerRole);
        return tenantMemberRow(target);
    }

    /**
     * 按当前租户和成员编号读取成员关系，确保租户后台不能修改其他企业成员。
     */
    private TenantMember loadTenantMemberForUpdate(TenantMemberMapper tenantMemberMapper, Long tenantId, Long memberId) {
        TenantMember member = tenantMemberMapper.selectOne(tenantScope(tenantId).tenantMemberQuery()
                .eq("id", memberId));
        if (member == null) {
            throw new IllegalArgumentException("成员不存在或不属于当前企业");
        }
        return member;
    }

    /**
     * 从数据库确认操作者是当前租户启用 owner，控制器传入的角色字符串不作为授权依据。
     */
    private List<TenantMember> lockAndRequireActiveOwner(TenantMemberMapper memberMapper,
                                                          Long tenantId, Long actorUserId) {
        List<TenantMember> owners = memberMapper.selectActiveOwnersForUpdate(tenantId);
        if (owners != null) {
            for (TenantMember owner : owners) {
                if (owner != null && actorUserId.equals(owner.getUserId())
                        && "owner".equals(owner.getRoleCode()) && "active".equals(owner.getStatus())) {
                    return owners;
                }
            }
        }
        throw new IllegalStateException("仅当前启用 owner 可执行所有者治理");
    }

    /**
     * 校验目标成员当前具有 owner 角色，避免专属状态流程被用于普通成员。
     */
    private void requireOwnerMember(TenantMember member) {
        if (member == null || !"owner".equals(member.getRoleCode())) {
            throw new IllegalArgumentException("目标成员不是 owner");
        }
    }

    /**
     * 统计锁定结果中的启用 owner 数量，空结果按零处理。
     */
    private int activeOwnerCount(List<TenantMember> owners) {
        return owners == null ? 0 : owners.size();
    }

    /**
     * 将真实成员关系转换为租户后台成员列表字段，并只暴露账号基础信息。
     */
    private Map<String, Object> tenantMemberRow(TenantMember member) {
        UserAccount account = loadUserAccount(member.getUserId());
        return tenantMemberRow(member, account);
    }

    /**
     * 将成员关系和已查询到的账号信息合并为接口字段，避免成员邀请后再次查询账号。
     */
    private Map<String, Object> tenantMemberRow(TenantMember member, UserAccount account) {
        return row(
                "memberId", member.getId(),
                "id", member.getId(),
                "tenantId", member.getTenantId(),
                "userId", member.getUserId(),
                "name", account == null ? "用户-" + member.getUserId() : account.getName(),
                "email", account == null ? "" : account.getEmail(),
                "roleCode", member.getRoleCode(),
                "departmentId", member.getDepartmentId(),
                "status", member.getStatus()
        );
    }

    /**
     * 在邀请成员前执行套餐成员容量校验，避免成员管理入口绕过套餐权益限制。
     */
    private void ensureMemberCapacity(Long tenantId) {
        CommercialLimitGuardService limitGuardService = commercialLimitGuardServiceProvider == null
                ? null : commercialLimitGuardServiceProvider.getIfAvailable();
        if (limitGuardService != null) {
            limitGuardService.assertQuotaAvailable(tenantId, "member.create", 1L);
        }
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.ensureMemberCapacity(tenantId);
        }
    }

    /**
     * 获取成员 Mapper，成员写操作必须真实落库。
     */
    private TenantMemberMapper requireTenantMemberMapper() {
        TenantMemberMapper tenantMemberMapper = tenantMemberMapperProvider.getIfAvailable();
        if (tenantMemberMapper == null) {
            throw new IllegalStateException("租户成员组件不可用");
        }
        return tenantMemberMapper;
    }

    /**
     * 获取用户账号 Mapper，邀请成员必须基于真实账号。
     */
    private UserAccountMapper requireUserAccountMapper() {
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null) {
            throw new IllegalStateException("用户账号组件不可用");
        }
        return userAccountMapper;
    }

    /**
     * 读取用户账号基础信息，成员列表缺失账号时降级显示用户编号。
     */
    private UserAccount loadUserAccount(Long userId) {
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null || userId == null) {
            return null;
        }
        return userAccountMapper.selectById(userId);
    }

    /**
     * 成员权限或状态变化后递增账号会话版本，确保旧 JWT 不能继续沿用旧成员权限。
     */
    private void bumpMemberSessionVersion(TenantMember member) {
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null || member == null || member.getUserId() == null) {
            return;
        }
        UserAccount account = userAccountMapper.selectById(member.getUserId());
        if (account == null) {
            return;
        }
        account.bumpSessionVersion();
        userAccountMapper.updateById(account);
    }

    /**
     * 写入租户审计日志，审计 Mapper 不可用时跳过以兼容无数据库单元测试。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 规范化租户成员角色，只允许写入当前租户后台支持的角色编码。
     */
    private String normalizeTenantRole(Object value) {
        String roleCode = optionalString(value);
        if (roleCode == null) {
            return "member";
        }
        if ("admin".equals(roleCode) || "member".equals(roleCode) || "owner".equals(roleCode)) {
            return roleCode;
        }
        throw new IllegalArgumentException("成员角色只能是 owner、admin 或 member");
    }

    /**
     * 规范化普通成员角色，明确排除 owner，owner 只能走专属授权和转移流程。
     */
    private String normalizeRegularTenantRole(Object value) {
        String roleCode = normalizeTenantRole(value);
        if ("owner".equals(roleCode)) {
            throw new IllegalArgumentException("owner 必须通过所有者专属流程授予");
        }
        return roleCode;
    }

    /**
     * 规范化成员启停状态，避免写入未知状态破坏租户登录和权限判断。
     */
    private String normalizeMemberStatus(Object value) {
        String status = stringValue(value, "成员状态不能为空");
        if ("active".equals(status) || "inactive".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("成员状态只能是 active 或 inactive");
    }

    /**
     * 读取必填字符串参数，并去除首尾空白。
     */
    private String stringValue(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 读取可选字符串参数，空字符串统一视为未传。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 读取可选长整型参数，选择器筛选项为空时不追加该条件。
     */
    private Long optionalLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        return Long.valueOf(String.valueOf(value).trim());
    }

    /**
     * 读取选择器返回数量，防止前端一次拉取过多成员影响页面响应。
     */
    private int limitValue(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return 20;
        }
        int limit = value instanceof Number ? ((Number) value).intValue()
                : Integer.parseInt(String.valueOf(value).trim());
        if (limit < 1) {
            return 20;
        }
        return Math.min(limit, 50);
    }

    /**
     * 计算当前用户可选择的负责人集合，数据范围组件缺失时按角色做安全兜底。
     */
    private List<Long> selectableOwnerUserIds(Long tenantId, Long currentUserId, String roleCode) {
        CrmDataScopeResolver resolver = crmDataScopeResolverProvider == null
                ? null : crmDataScopeResolverProvider.getIfAvailable();
        if (resolver != null) {
            return resolver.readableOwnerUserIds(tenantId, currentUserId, roleCode, null);
        }
        if (roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode) || "tenant_admin".equals(roleCode)) {
            return null;
        }
        List<Long> ids = new ArrayList<>();
        if (currentUserId != null) {
            ids.add(currentUserId);
        }
        return ids;
    }

    /**
     * 判断成员是否满足租户、启用状态、部门和负责人范围条件。
     */
    private boolean matchesSelectableMember(Long tenantId, Long departmentId, List<Long> allowedOwnerIds,
                                            TenantMember member) {
        if (member == null || !tenantId.equals(member.getTenantId())) {
            return false;
        }
        if (!"active".equals(member.getStatus()) || member.getUserId() == null) {
            return false;
        }
        if (departmentId != null && !departmentId.equals(member.getDepartmentId())) {
            return false;
        }
        return allowedOwnerIds == null || allowedOwnerIds.contains(member.getUserId());
    }

    /**
     * 判断成员账号是否命中选择器关键词，支持姓名、邮箱和用户编号。
     */
    private boolean matchesKeyword(TenantMember member, UserAccount account, String keyword) {
        if (keyword == null) {
            return true;
        }
        String normalized = keyword.toLowerCase();
        String name = account == null ? "" : String.valueOf(account.getName()).toLowerCase();
        String email = account == null ? "" : String.valueOf(account.getEmail()).toLowerCase();
        String userId = String.valueOf(member.getUserId());
        return name.contains(normalized) || email.contains(normalized) || userId.contains(normalized);
    }

    /**
     * 将成员关系转换为选择器选项，提交值统一使用 userId。
     */
    private Map<String, Object> tenantMemberOption(TenantMember member, UserAccount account) {
        String name = account == null ? "用户-" + member.getUserId() : account.getName();
        String email = account == null ? "" : account.getEmail();
        return row(
                "id", member.getUserId(),
                "userId", member.getUserId(),
                "memberId", member.getId(),
                "label", name,
                "name", name,
                "subtitle", email,
                "email", email,
                "roleCode", member.getRoleCode(),
                "departmentId", member.getDepartmentId(),
                "status", member.getStatus()
        );
    }

    /**
     * 创建当前租户的查询工厂，统一追加 tenant_id 边界条件。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 构造接口返回行，保持旧控制台接口的 Map 响应结构。
     */
    private Map<String, Object> row(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
