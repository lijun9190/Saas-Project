package com.aicode.saas.service;

import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 租户客户可见性服务，集中处理客户负责人范围、显式协作范围和详情二次权限校验。
 */
@Component
public class TenantCustomerVisibilityService {
    private final ObjectProvider<RbacPermissionService> rbacPermissionServiceProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider;
    private final ObjectProvider<TenantDataScopeService> tenantDataScopeServiceProvider;

    /**
     * 注入数据范围、组织结构和协作范围依赖，组件缺失时保持本人范围安全兜底。
     */
    public TenantCustomerVisibilityService(ObjectProvider<RbacPermissionService> rbacPermissionServiceProvider,
                                           ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                           ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider,
                                           ObjectProvider<TenantDataScopeService> tenantDataScopeServiceProvider) {
        this.rbacPermissionServiceProvider = rbacPermissionServiceProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.tenantDepartmentMapperProvider = tenantDepartmentMapperProvider;
        this.tenantDataScopeServiceProvider = tenantDataScopeServiceProvider;
    }

    /**
     * 对客户查询追加当前用户可读范围，负责人范围之外补充显式共享客户 ID。
     */
    public <T> void applyReadableScope(QueryWrapper<T> query, Long tenantId, Long currentUserId,
                                       String roleCode, String objectType) {
        applyOwnerOrSharedScope(query, readableOwnerUserIds(tenantId, currentUserId, roleCode, null),
                sharedObjectIds(tenantId, currentUserId, objectType));
    }

    /**
     * 解析当前用户可读负责人集合，返回 null 表示全租户可读。
     */
    public List<Long> readableOwnerUserIds(Long tenantId, Long currentUserId, String roleCode,
                                           Long requestedOwnerUserId) {
        return dataScopeResolver().readableOwnerUserIds(tenantId, currentUserId, roleCode, requestedOwnerUserId);
    }

    /**
     * 校验客户对象详情可读性，优先使用协作数据范围，缺失时回退负责人范围。
     */
    public boolean canReadCustomerObject(Long tenantId, Long currentUserId, String roleCode,
                                         Long customerId, Long ownerUserId) {
        TenantDataScopeService service = optionalTenantDataScopeService();
        if (service != null) {
            return service.canReadObject(tenantId, currentUserId, roleCode, "customer", customerId, ownerUserId);
        }
        return canReadOwner(ownerUserId, tenantId, currentUserId, roleCode);
    }

    /**
     * 校验实体负责人是否在当前可读范围内。
     */
    public boolean canReadOwner(Long ownerUserId, Long tenantId, Long currentUserId, String roleCode) {
        return dataScopeResolver().canReadOwner(ownerUserId, tenantId, currentUserId, roleCode);
    }

    /**
     * 对查询追加负责人集合条件，null 表示全量，空集合表示无可读数据。
     */
    public <T> void applyOwnerScope(QueryWrapper<T> query, List<Long> ownerUserIds) {
        if (ownerUserIds == null) {
            return;
        }
        if (ownerUserIds.isEmpty()) {
            query.apply("1 = 0");
        } else if (ownerUserIds.size() == 1) {
            query.eq("owner_user_id", ownerUserIds.get(0));
        } else {
            query.in("owner_user_id", ownerUserIds);
        }
    }

    /**
     * 对查询追加负责人或共享对象条件，空负责人且无共享对象时返回空结果。
     */
    public <T> void applyOwnerOrSharedScope(QueryWrapper<T> query, List<Long> ownerUserIds,
                                            List<Long> sharedObjectIds) {
        if (ownerUserIds == null) {
            return;
        }
        boolean hasOwners = !ownerUserIds.isEmpty();
        boolean hasShared = sharedObjectIds != null && !sharedObjectIds.isEmpty();
        if (!hasOwners && !hasShared) {
            query.apply("1 = 0");
            return;
        }
        query.and(wrapper -> {
            if (hasOwners) {
                wrapper.in("owner_user_id", ownerUserIds);
            }
            if (hasShared) {
                if (hasOwners) {
                    wrapper.or();
                }
                wrapper.in("id", sharedObjectIds);
            }
        });
    }

    /**
     * 读取当前用户被共享的对象编号，协作服务未装配时保持旧权限行为。
     */
    public List<Long> sharedObjectIds(Long tenantId, Long currentUserId, String objectType) {
        TenantDataScopeService service = optionalTenantDataScopeService();
        if (service == null) {
            return new ArrayList<>();
        }
        return service.sharedObjectIds(tenantId, currentUserId, objectType);
    }

    /**
     * 获取通用 CRM 数据范围解析器，复用角色和组织结构范围计算。
     */
    private CrmDataScopeResolver dataScopeResolver() {
        return new CrmDataScopeResolver(rbacPermissionServiceProvider, tenantMemberMapperProvider,
                tenantDepartmentMapperProvider);
    }

    private TenantDataScopeService optionalTenantDataScopeService() {
        return tenantDataScopeServiceProvider == null ? null : tenantDataScopeServiceProvider.getIfAvailable();
    }
}
