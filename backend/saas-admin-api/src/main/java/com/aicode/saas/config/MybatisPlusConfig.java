package com.aicode.saas.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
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
     * 注册 MySQL 分页拦截器，确保 BaseMapper.selectPage 在真实数据库下生成 limit 分页 SQL。
     */
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return interceptor;
    }
}
