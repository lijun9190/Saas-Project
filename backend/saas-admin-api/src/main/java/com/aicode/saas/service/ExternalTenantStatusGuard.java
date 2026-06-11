package com.aicode.saas.service;

import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 外部入口租户状态守卫，为无 JWT 的公开表单和开放 API 提供失败关闭校验。
 */
@Service
public class ExternalTenantStatusGuard {
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final boolean testBypass;

    /**
     * 注入租户 Mapper，生产外部入口必须从租户主表确认企业处于 active 状态。
     */
    @Autowired
    public ExternalTenantStatusGuard(ObjectProvider<TenantMapper> tenantMapperProvider) {
        this(tenantMapperProvider, false);
    }

    /**
     * 创建兼容旧单元测试构造器的守卫，生产 Spring 装配不会启用该绕过。
     */
    private ExternalTenantStatusGuard(ObjectProvider<TenantMapper> tenantMapperProvider, boolean testBypass) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.testBypass = testBypass;
    }

    /**
     * 校验外部资源所属租户存在且启用，组件不可用或状态异常时统一拒绝。
     */
    public void requireActive(Long tenantId) {
        if (testBypass) {
            return;
        }
        if (tenantId == null) {
            throw new IllegalStateException("企业状态不可用");
        }
        TenantMapper tenantMapper = tenantMapperProvider == null ? null : tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            throw new IllegalStateException("企业状态组件不可用");
        }
        Tenant tenant;
        try {
            tenant = tenantMapper.selectById(tenantId);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("企业状态校验失败");
        }
        if (tenant == null) {
            throw new IllegalStateException("企业不存在或已停用");
        }
        if (!"active".equals(tenant.getStatus())) {
            throw new IllegalStateException("企业已停用，请联系平台运营");
        }
    }

    /**
     * 为旧测试构造器提供无数据库兼容实例，避免改变生产装配的失败关闭语义。
     */
    public static ExternalTenantStatusGuard testBypass() {
        return new ExternalTenantStatusGuard(null, true);
    }
}
