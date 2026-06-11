package com.aicode.saas.config;

import com.aicode.saas.security.TenantSqlContext;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 配置，统一扫描 SaaS 各业务模块的 Mapper，并注册真实分页插件。
 */
@Configuration
@ConditionalOnProperty(name = "saas.mybatis.enabled", havingValue = "true", matchIfMissing = true)
@MapperScan("com.aicode.saas.module.**.mapper")
public class MybatisPlusConfig {
    /**
     * 先注册租户隔离再注册 MySQL 分页，确保分页前 SQL 已收敛到可信租户。
     */
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(tenantLineHandler()));
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return interceptor;
    }

    /**
     * 构造租户表默认保护策略，平台和任务只能通过显式绕过作用域跳过。
     */
    private TenantLineHandler tenantLineHandler() {
        return new TenantLineHandler() {
            /**
             * 从请求或任务线程上下文读取可信租户编号，缺失时拒绝生成租户 SQL。
             */
            @Override
            public Expression getTenantId() {
                return new LongValue(TenantSqlContext.requireTenantId());
            }

            /**
             * 纯租户业务表默认追加租户条件，显式绕过作用域允许平台合法跨租户聚合。
             */
            @Override
            public boolean ignoreTable(String tableName) {
                if (TenantSqlContext.isBypassed()) {
                    return true;
                }
                return !TenantTableRegistry.isTenantScoped(tableName);
            }
        };
    }
}
