package com.aicode.saas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * SaaS 后台 API 启动类，负责启动 Spring Boot 管理端服务。
 */
@SpringBootApplication
@EnableScheduling
public class SaasAdminApplication {

    /**
     * 启动后台 API 服务，后续会加载租户、CRM、计费和审计等模块。
     */
    public static void main(String[] args) {
        SpringApplication.run(SaasAdminApplication.class, args);
    }
}
