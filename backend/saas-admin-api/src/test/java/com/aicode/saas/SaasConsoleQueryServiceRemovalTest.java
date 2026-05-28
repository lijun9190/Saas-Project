package com.aicode.saas;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 旧控制台巨型门面移除测试，确保生产代码不再保留可被新入口继续依赖的聚合服务。
 */
class SaasConsoleQueryServiceRemovalTest {

    /**
     * 验证旧控制台巨型门面源码已经移除，控制台后台只能通过拆分后的领域服务装配业务能力。
     */
    @Test
    void shouldRemoveLegacyConsoleQueryServiceSource() {
        assertTrue(Files.notExists(Paths.get(
                "src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java")));
    }
}
