package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ObjectSharingMapper;
import com.aicode.saas.module.crm.model.ObjectSharing;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户数据范围服务，组合角色负责人范围和显式对象协作关系生成查询边界。
 */
@Service
public class TenantDataScopeService {
    private final CrmDataScopeResolver dataScopeResolver;
    private final ObjectSharingMapper objectSharingMapper;

    /**
     * 注入角色数据范围解析器和对象共享 Mapper，协作权限只能作为后端查询补充条件。
     */
    public TenantDataScopeService(CrmDataScopeResolver dataScopeResolver, ObjectSharingMapper objectSharingMapper) {
        this.dataScopeResolver = dataScopeResolver;
        this.objectSharingMapper = objectSharingMapper;
    }

    /**
     * 解析指定 CRM 对象的可读范围，ownerUserIds 为 null 表示全租户，sharedObjectIds 表示协作补充对象。
     */
    public Map<String, Object> resolveObjectScope(Long tenantId, Long currentUserId, String roleCode,
                                                  String objectType, Long requestedOwnerUserId) {
        List<Long> ownerUserIds = dataScopeResolver.readableOwnerUserIds(tenantId, currentUserId, roleCode,
                requestedOwnerUserId);
        List<Long> sharedObjectIds = sharedObjectIds(tenantId, currentUserId, objectType);
        Map<String, Object> scope = new LinkedHashMap<>();
        scope.put("ownerUserIds", ownerUserIds);
        scope.put("sharedObjectIds", sharedObjectIds);
        scope.put("scopeMode", ownerUserIds == null ? "all"
                : (sharedObjectIds.isEmpty() ? "owner" : "self_and_shared"));
        return scope;
    }

    /**
     * 查询当前用户被授予的启用共享对象编号，租户和对象类型都必须来自服务端参数。
     */
    /**
     * 查询当前用户在指定对象类型上的协作对象编号，供业务查询追加 ID 白名单。
     */
    public List<Long> sharedObjectIds(Long tenantId, Long currentUserId, String objectType) {
        List<ObjectSharing> sharings = objectSharingMapper.selectList(new QueryWrapper<ObjectSharing>()
                .eq("tenant_id", tenantId)
                .eq("shared_user_id", currentUserId)
                .eq("object_type", objectType)
                .eq("status", "active"));
        List<Long> objectIds = new ArrayList<>();
        if (sharings != null) {
            for (ObjectSharing sharing : sharings) {
                if (sharing != null && sharing.getObjectId() != null) {
                    objectIds.add(sharing.getObjectId());
                }
            }
        }
        return objectIds;
    }

    /**
     * 判断当前用户是否可读取指定对象，负责人范围和显式协作任一命中即可放行。
     */
    public boolean canReadObject(Long tenantId, Long currentUserId, String roleCode,
                                 String objectType, Long objectId, Long ownerUserId) {
        if (dataScopeResolver.canReadOwner(ownerUserId, tenantId, currentUserId, roleCode)) {
            return true;
        }
        return sharedObjectIds(tenantId, currentUserId, objectType).contains(objectId);
    }

    /**
     * 判断当前用户是否可修改指定对象，负责人范围直接放行，共享对象仅接受跟进或编辑权限。
     */
    public boolean canWriteObject(Long tenantId, Long currentUserId, String roleCode,
                                  String objectType, Long objectId, Long ownerUserId) {
        if (dataScopeResolver.canReadOwner(ownerUserId, tenantId, currentUserId, roleCode)) {
            return true;
        }
        List<ObjectSharing> sharings = objectSharingMapper.selectList(new QueryWrapper<ObjectSharing>()
                .eq("tenant_id", tenantId)
                .eq("shared_user_id", currentUserId)
                .eq("object_type", objectType)
                .eq("object_id", objectId)
                .eq("status", "active"));
        if (sharings == null) {
            return false;
        }
        for (ObjectSharing sharing : sharings) {
            // Mapper 条件之外再次核对对象身份，防止异常返回或测试替身混入其他共享记录。
            if (sharing != null
                    && tenantId.equals(sharing.getTenantId())
                    && currentUserId.equals(sharing.getSharedUserId())
                    && objectType.equals(sharing.getObjectType())
                    && objectId.equals(sharing.getObjectId())
                    && ("follow".equals(sharing.getPermission()) || "edit".equals(sharing.getPermission()))) {
                return true;
            }
        }
        return false;
    }
}
