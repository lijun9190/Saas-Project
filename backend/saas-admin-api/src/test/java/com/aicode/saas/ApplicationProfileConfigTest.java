package com.aicode.saas;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * 应用 profile 配置测试，避免默认配置误将开发 profile 带入生产部署。
 */
class ApplicationProfileConfigTest {

    /**
     * 验证默认 application.yml 不激活 dev profile，生产和本地环境必须显式指定。
     */
    @Test
    void shouldNotActivateDevProfileByDefault() throws Exception {
        String content = new String(Files.readAllBytes(Paths.get("src/main/resources/application.yml")),
                StandardCharsets.UTF_8);

        assertFalse(content.contains("active: dev"), "默认配置不能激活 dev profile");
    }
}
