package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ObjectSharingMapper;
import com.aicode.saas.module.crm.model.ObjectSharing;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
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
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入共享关系和成员 Mapper，新增协作人前必须确认成员属于当前租户。
     */
    public TenantObjectSharingService(ObjectSharingMapper objectSharingMapper, TenantMemberMapper tenantMemberMapper) {
        this(objectSharingMapper, tenantMemberMapper, null);
    }

    /**
     * 注入共享关系、成员和审计 Mapper，协作关系变更必须可追溯。
     */
    @Autowired
    public TenantObjectSharingService(ObjectSharingMapper objectSharingMapper, TenantMemberMapper tenantMemberMapper,
                                      ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.objectSharingMapper = objectSharingMapper;
        this.tenantMemberMapper = tenantMemberMapper;
        this.auditLogMapperProvider = auditLogMapperProvider;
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
        writeAudit(tenantId, createdBy, "object_sharing.added", objectType, objectId,
                "新增协作人 " + sharedUserId + " 权限 " + permission);
        return sharingRow(sharing);
    }

    /**
     * 查询对象协作人列表，只返回当前租户当前对象仍启用的共享关系。
     */
    public List<Map<String, Object>> sharings(Long tenantId, String objectType, Long objectId) {
        ensureSupportedObjectType(objectType);
        List<ObjectSharing> sharings = objectSharingMapper.selectList(new QueryWrapper<ObjectSharing>()
                .eq("tenant_id", tenantId)
                .eq("object_type", objectType)
                .eq("object_id", objectId)
                .eq("status", "active")
                .orderByDesc("created_at"));
        List<Map<String, Object>> rows = new java.util.ArrayList<>();
        if (sharings == null) {
            return rows;
        }
        for (ObjectSharing sharing : sharings) {
            if (sharing != null && tenantId.equals(sharing.getTenantId())
                    && objectType.equals(sharing.getObjectType()) && objectId.equals(sharing.getObjectId())) {
                rows.add(sharingRow(sharing));
            }
        }
        return rows;
    }

    /**
     * 移除对象协作人，采用停用状态保留历史，便于后续审计追踪。
     */
    public Map<String, Object> removeSharing(Long tenantId, String objectType, Long objectId,
                                             Long sharingId, Long actorUserId) {
        ensureSupportedObjectType(objectType);
        int updated = objectSharingMapper.update(null, new UpdateWrapper<ObjectSharing>()
                .set("status", "disabled")
                .eq("tenant_id", tenantId)
                .eq("object_type", objectType)
                .eq("object_id", objectId)
                .eq("id", sharingId)
                .eq("status", "active"));
        if (updated <= 0) {
            throw new IllegalArgumentException("协作人不存在或已移除");
        }
        writeAudit(tenantId, actorUserId, "object_sharing.removed", objectType, objectId,
                "移除协作关系 " + sharingId);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("sharingId", sharingId);
        row.put("removed", true);
        return row;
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

    /**
     * 写入协作关系变更审计，审计不可用时不阻断业务测试和早期启动。
     */
    private void writeAudit(Long tenantId, Long actorUserId, String action, String objectType,
                            Long objectId, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            AuditLog auditLog = new AuditLog(null, tenantId, actorUserId, action, detail);
            auditLog.markObject(objectType, objectId, "high");
            mapper.insert(auditLog);
        }
    }
}
