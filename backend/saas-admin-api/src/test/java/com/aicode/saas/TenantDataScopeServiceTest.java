package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ObjectSharingMapper;
import com.aicode.saas.module.crm.model.ObjectSharing;
import com.aicode.saas.service.CrmDataScopeResolver;
import com.aicode.saas.service.TenantDataScopeService;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户数据范围服务测试，验证本人、部门和协作对象组合后的可信查询边界。
 */
class TenantDataScopeServiceTest {

    /**
     * 验证本人及协作范围会保留本人负责人条件，并额外返回当前用户被共享的对象编号。
     */
    @Test
    void shouldResolveSelfAndSharedObjectScope() {
        CrmDataScopeResolver resolver = mock(CrmDataScopeResolver.class);
        ObjectSharingMapper sharingMapper = mock(ObjectSharingMapper.class);
        when(resolver.readableOwnerUserIds(88L, 20L, "member", null)).thenReturn(Arrays.asList(20L));
        when(sharingMapper.selectList(any())).thenReturn(Arrays.asList(
                new ObjectSharing(1L, 88L, "customer", 501L, 21L, "read", 20L),
                new ObjectSharing(2L, 88L, "customer", 502L, 22L, "follow", 20L)
        ));
        TenantDataScopeService service = new TenantDataScopeService(resolver, sharingMapper);

        Map<String, Object> scope = service.resolveObjectScope(88L, 20L, "member", "customer", null);

        assertEquals(Arrays.asList(20L), scope.get("ownerUserIds"));
        assertEquals(Arrays.asList(501L, 502L), scope.get("sharedObjectIds"));
        assertEquals("self_and_shared", scope.get("scopeMode"));
    }

    /**
     * 验证全租户角色不需要追加负责人条件，但仍按租户边界读取协作对象以保持统计口径一致。
     */
    @Test
    void shouldKeepAllTenantOwnerScopeAsNull() {
        CrmDataScopeResolver resolver = mock(CrmDataScopeResolver.class);
        ObjectSharingMapper sharingMapper = mock(ObjectSharingMapper.class);
        when(resolver.readableOwnerUserIds(88L, 10L, "admin", null)).thenReturn(null);
        when(sharingMapper.selectList(any())).thenReturn(Arrays.asList());
        TenantDataScopeService service = new TenantDataScopeService(resolver, sharingMapper);

        Map<String, Object> scope = service.resolveObjectScope(88L, 10L, "admin", "customer", null);

        assertNull(scope.get("ownerUserIds"));
        assertEquals(Arrays.asList(), scope.get("sharedObjectIds"));
        assertEquals("all", scope.get("scopeMode"));
    }

    /**
     * 验证非负责人也可通过显式共享对象获得读取权限，未共享对象仍被拒绝。
     */
    @Test
    void shouldAllowReadWhenObjectIsSharedExplicitly() {
        CrmDataScopeResolver resolver = mock(CrmDataScopeResolver.class);
        ObjectSharingMapper sharingMapper = mock(ObjectSharingMapper.class);
        when(resolver.canReadOwner(99L, 88L, 20L, "member")).thenReturn(false);
        when(sharingMapper.selectList(any())).thenReturn(Arrays.asList(
                new ObjectSharing(1L, 88L, "customer", 501L, 20L, "read", 10L)
        ));
        TenantDataScopeService service = new TenantDataScopeService(resolver, sharingMapper);

        assertEquals(true, service.canReadObject(88L, 20L, "member", "customer", 501L, 99L));
        assertEquals(false, service.canReadObject(88L, 20L, "member", "customer", 502L, 99L));
    }

    /**
     * 验证只读共享不能修改对象，跟进和编辑共享可以进入写流程。
     */
    @Test
    void shouldRequireWritableSharingPermissionForObjectChanges() {
        CrmDataScopeResolver resolver = mock(CrmDataScopeResolver.class);
        ObjectSharingMapper sharingMapper = mock(ObjectSharingMapper.class);
        when(resolver.canReadOwner(99L, 88L, 20L, "member")).thenReturn(false);
        when(sharingMapper.selectList(any())).thenReturn(Arrays.asList(
                new ObjectSharing(1L, 88L, "customer", 501L, 20L, "read", 10L),
                new ObjectSharing(2L, 88L, "customer", 502L, 20L, "follow", 10L),
                new ObjectSharing(3L, 88L, "customer", 503L, 20L, "edit", 10L)
        ));
        TenantDataScopeService service = new TenantDataScopeService(resolver, sharingMapper);

        assertEquals(false, service.canWriteObject(88L, 20L, "member", "customer", 501L, 99L));
        assertEquals(true, service.canWriteObject(88L, 20L, "member", "customer", 502L, 99L));
        assertEquals(true, service.canWriteObject(88L, 20L, "member", "customer", 503L, 99L));
    }
}
