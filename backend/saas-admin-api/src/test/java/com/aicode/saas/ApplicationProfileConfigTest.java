package com.aicode.saas;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 应用 profile 配置测试，固化本项目默认使用开发配置文件的协作规则。
 */
class ApplicationProfileConfigTest {

    /**
     * 验证默认 application.yml 激活 dev profile，测试不能要求删除默认开发配置。
     */
    @Test
    void shouldActivateDevProfileByDefault() throws Exception {
        String content = new String(Files.readAllBytes(Paths.get("src/main/resources/application.yml")),
                StandardCharsets.UTF_8);

        assertTrue(content.contains("active: dev"), "默认配置必须保留 dev profile");
    }
}
