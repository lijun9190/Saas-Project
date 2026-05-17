package com.aicode.saas.config;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 配置，统一扫描 SaaS 各业务模块的 Mapper。
 */
@Configuration
@ConditionalOnProperty(name = "saas.mybatis.enabled", havingValue = "true", matchIfMissing = true)
@MapperScan("com.aicode.saas.module.**.mapper")
public class MybatisPlusConfig {
}
