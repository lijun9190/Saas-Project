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

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * MyBatis-Plus 配置，统一扫描 SaaS 各业务模块的 Mapper，并注册真实分页插件。
 */
@Configuration
@ConditionalOnProperty(name = "saas.mybatis.enabled", havingValue = "true", matchIfMissing = true)
@MapperScan("com.aicode.saas.module.**.mapper")
public class MybatisPlusConfig {
    private static final Set<String> TENANT_PILOT_TABLES = new HashSet<>(Arrays.asList(
            "crm_customer", "crm_lead", "crm_ticket"
    ));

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
     * 构造首批 CRM 表租户策略，平台和任务只能通过显式绕过作用域跳过。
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
             * 仅灰度保护首批高风险 CRM 表，显式绕过作用域允许平台跨租户聚合。
             */
            @Override
            public boolean ignoreTable(String tableName) {
                if (TenantSqlContext.isBypassed()) {
                    return true;
                }
                String normalized = tableName == null ? "" : tableName.replace("`", "")
                        .toLowerCase(Locale.ROOT);
                return !TENANT_PILOT_TABLES.contains(normalized);
            }
        };
    }
}
