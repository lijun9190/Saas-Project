package com.aicode.saas.service.support;

import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 控制台展示名称解析组件，统一处理租户名称和操作者名称的安全展示规则。
 */
@Component
public class ConsoleDisplayNameResolver {
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;

    /**
     * 注入展示名称解析所需 Mapper，Mapper 缺失时返回带 ID 的占位文案兼容无数据库场景。
     */
    @Autowired
    public ConsoleDisplayNameResolver(ObjectProvider<TenantMapper> tenantMapperProvider,
                                      ObjectProvider<UserAccountMapper> userAccountMapperProvider) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
    }

    /**
     * 查询租户名称，真实记录缺失时保留 ID 文案方便平台排查脏数据。
     */
    public String tenantName(Long tenantId) {
        if (tenantId == null) {
            return "未知租户";
        }
        TenantMapper tenantMapper = tenantMapperProvider == null ? null : tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            return "租户-" + tenantId;
        }
        Tenant tenant = tenantMapper.selectById(tenantId);
        return tenant == null ? "租户-" + tenantId : tenant.getName();
    }

    /**
     * 查询操作者姓名，避免平台页面展示密码摘要或其他敏感账号字段。
     */
    public String actorName(Long userId) {
        if (userId == null) {
            return "未知用户";
        }
        UserAccount account = loadUserAccount(userId);
        return account == null ? "用户-" + userId : account.getName();
    }

    /**
     * 查询可为空的操作者姓名，订单尚未处理时不展示“用户-null”这类占位文本。
     */
    public String nullableActorName(Long userId) {
        return userId == null ? null : actorName(userId);
    }

    /**
     * 查询用户账号基础信息，调用方只使用姓名和邮箱等非敏感展示字段。
     */
    public UserAccount loadUserAccount(Long userId) {
        UserAccountMapper userAccountMapper = userAccountMapperProvider == null
                ? null : userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null || userId == null) {
            return null;
        }
        return userAccountMapper.selectById(userId);
    }
}
