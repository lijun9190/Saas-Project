package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ObjectSharingMapper;
import com.aicode.saas.module.crm.model.ObjectSharing;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantObjectSharingService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 对象协作人服务测试，验证客户、商机、合同和工单共享关系的通用模型。
 */
class TenantObjectSharingServiceTest {

    /**
     * 验证新增对象协作关系时会校验租户成员、对象类型、权限和重复关系。
     */
    @Test
    void shouldCreateObjectSharingForSupportedCrmObject() {
        ObjectSharingMapper sharingMapper = mock(ObjectSharingMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 21L, "member"));
        when(sharingMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(sharingMapper.insert(any(ObjectSharing.class))).thenAnswer(invocation -> {
            ObjectSharing sharing = invocation.getArgument(0);
            sharing.assignIdForTest(700L);
            return 1;
        });
        TenantObjectSharingService service = new TenantObjectSharingService(sharingMapper, memberMapper);

        Map<String, Object> row = service.addSharing(88L, "opportunity", 6001L, 21L, "follow", 20L);

        assertEquals(700L, row.get("id"));
        assertEquals("opportunity", row.get("objectType"));
        assertEquals(6001L, row.get("objectId"));
        assertEquals(21L, row.get("sharedUserId"));
        verify(sharingMapper).insert(any(ObjectSharing.class));
    }

    /**
     * 验证同一对象同一协作人不能重复添加，避免共享权限语义出现多条冲突记录。
     */
    @Test
    void shouldRejectDuplicateObjectSharing() {
        ObjectSharingMapper sharingMapper = mock(ObjectSharingMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 21L, "member"));
        when(sharingMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new ObjectSharing(700L, 88L, "customer", 501L, 21L, "read", 20L));
        TenantObjectSharingService service = new TenantObjectSharingService(sharingMapper, memberMapper);

        assertThrows(IllegalArgumentException.class,
                () -> service.addSharing(88L, "customer", 501L, 21L, "read", 20L));
    }

    /**
     * 验证新增协作人会写入高风险审计，便于追踪对象权限变化。
     */
    @Test
    void shouldWriteAuditWhenCreatingObjectSharing() {
        ObjectSharingMapper sharingMapper = mock(ObjectSharingMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 21L, "member"));
        when(sharingMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantObjectSharingService service = new TenantObjectSharingService(sharingMapper, memberMapper,
                provider(auditLogMapper));

        service.addSharing(88L, "customer", 501L, 21L, "read", 20L);

        verify(auditLogMapper).insert(argThat((AuditLog log) -> "object_sharing.added".equals(log.getAction())
                && "customer".equals(log.getObjectType())
                && "high".equals(log.getRiskLevel())));
    }

    /**
     * 验证移除协作关系采用状态停用并写入审计，不直接删除历史记录。
     */
    @Test
    void shouldDisableSharingAndWriteAuditWhenRemoving() {
        ObjectSharingMapper sharingMapper = mock(ObjectSharingMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(sharingMapper.update(any(), any())).thenReturn(1);
        TenantObjectSharingService service = new TenantObjectSharingService(sharingMapper, memberMapper,
                provider(auditLogMapper));

        Map<String, Object> row = service.removeSharing(88L, "customer", 501L, 700L, 20L);

        assertEquals(true, row.get("removed"));
        verify(sharingMapper).update(any(), any());
        verify(auditLogMapper).insert(argThat((AuditLog log) -> "object_sharing.removed".equals(log.getAction())
                && "customer".equals(log.getObjectType())
                && "high".equals(log.getRiskLevel())));
    }

    @SuppressWarnings("unchecked")
    private <T> org.springframework.beans.factory.ObjectProvider<T> provider(T value) {
        org.springframework.beans.factory.ObjectProvider<T> provider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
