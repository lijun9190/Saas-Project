package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ObjectSharingMapper;
import com.aicode.saas.module.crm.model.ObjectSharing;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户对象协作服务，统一维护客户、商机、合同和工单的显式协作人关系。
 */
@Service
public class TenantObjectSharingService {
    private static final List<String> SUPPORTED_OBJECT_TYPES = Arrays.asList("customer", "opportunity", "contract", "ticket");
    private static final List<String> SUPPORTED_PERMISSIONS = Arrays.asList("read", "follow", "edit");

    private final ObjectSharingMapper objectSharingMapper;
    private final TenantMemberMapper tenantMemberMapper;

    /**
     * 注入共享关系和成员 Mapper，新增协作人前必须确认成员属于当前租户。
     */
    public TenantObjectSharingService(ObjectSharingMapper objectSharingMapper, TenantMemberMapper tenantMemberMapper) {
        this.objectSharingMapper = objectSharingMapper;
        this.tenantMemberMapper = tenantMemberMapper;
    }

    /**
     * 新增对象协作人，同一租户同一对象同一成员只能存在一条启用关系。
     */
    public Map<String, Object> addSharing(Long tenantId, String objectType, Long objectId, Long sharedUserId,
                                          String permission, Long createdBy) {
        ensureSupportedObjectType(objectType);
        ensureSupportedPermission(permission);
        ensureActiveMember(tenantId, sharedUserId);
        ObjectSharing existing = objectSharingMapper.selectOne(new QueryWrapper<ObjectSharing>()
                .eq("tenant_id", tenantId)
                .eq("object_type", objectType)
                .eq("object_id", objectId)
                .eq("shared_user_id", sharedUserId)
                .eq("status", "active"));
        if (existing != null) {
            throw new IllegalArgumentException("协作人已存在");
        }
        ObjectSharing sharing = new ObjectSharing(null, tenantId, objectType, objectId, sharedUserId,
                permission, createdBy);
        objectSharingMapper.insert(sharing);
        return sharingRow(sharing);
    }

    /**
     * 校验协作成员仍是当前租户启用成员，避免把共享权限授予外部用户。
     */
    private void ensureActiveMember(Long tenantId, Long sharedUserId) {
        TenantMember member = tenantMemberMapper.selectOne(new QueryWrapper<TenantMember>()
                .eq("tenant_id", tenantId)
                .eq("user_id", sharedUserId)
                .eq("status", "active"));
        if (member == null) {
            throw new IllegalArgumentException("协作成员不存在或已停用");
        }
    }

    /**
     * 校验对象类型仅限第一版支持范围，避免协作权限扩散到未知对象。
     */
    private void ensureSupportedObjectType(String objectType) {
        if (!SUPPORTED_OBJECT_TYPES.contains(objectType)) {
            throw new IllegalArgumentException("对象类型不支持");
        }
    }

    /**
     * 校验协作权限枚举，避免写入无业务语义的权限值。
     */
    private void ensureSupportedPermission(String permission) {
        if (!SUPPORTED_PERMISSIONS.contains(permission)) {
            throw new IllegalArgumentException("协作权限不支持");
        }
    }

    /**
     * 将共享关系转换为接口行，字段命名贴近前端协作人语义。
     */
    private Map<String, Object> sharingRow(ObjectSharing sharing) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", sharing.getId());
        row.put("tenantId", sharing.getTenantId());
        row.put("objectType", sharing.getObjectType());
        row.put("objectId", sharing.getObjectId());
        row.put("sharedUserId", sharing.getSharedUserId());
        row.put("permission", sharing.getPermission());
        row.put("status", sharing.getStatus());
        row.put("createdBy", sharing.getCreatedBy());
        return row;
    }
}
