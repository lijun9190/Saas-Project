package com.aicode.saas.service;

import com.aicode.saas.security.TenantSqlContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.function.Supplier;

/**
 * 租户 SQL 作用域执行器，为开放接口、公开入口和调度任务建立可恢复的数据库租户边界。
 */
@Service
public class TenantSqlScopeExecutor {
    private static final Logger log = LoggerFactory.getLogger(TenantSqlScopeExecutor.class);

    /**
     * 在指定租户作用域内执行并返回结果，异常路径也会恢复调用前上下文。
     */
    public <T> T withTenant(Long tenantId, Supplier<T> action) {
        if (action == null) {
            throw new IllegalArgumentException("租户 SQL 操作不能为空");
        }
        try (TenantSqlContext.Scope ignored = TenantSqlContext.openTenant(tenantId)) {
            return action.get();
        }
    }

    /**
     * 在指定租户作用域内执行无返回值操作。
     */
    public void withTenant(Long tenantId, Runnable action) {
        withTenant(tenantId, () -> {
            action.run();
            return null;
        });
    }

    /**
     * 在带原因的平台绕过作用域内执行并记录最小化日志，不记录业务数据或 SQL 参数。
     */
    public <T> T withBypass(String reason, Supplier<T> action) {
        if (action == null) {
            throw new IllegalArgumentException("租户隔离绕过操作不能为空");
        }
        try (TenantSqlContext.Scope ignored = TenantSqlContext.openBypass(reason)) {
            log.info("执行租户隔离显式绕过: reason={}", reason);
            return action.get();
        }
    }

    /**
     * 在带原因的平台绕过作用域内执行无返回值操作。
     */
    public void withBypass(String reason, Runnable action) {
        withBypass(reason, () -> {
            action.run();
            return null;
        });
    }
}
