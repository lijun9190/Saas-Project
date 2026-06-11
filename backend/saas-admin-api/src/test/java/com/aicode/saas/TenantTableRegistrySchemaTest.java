package com.aicode.saas;

import com.aicode.saas.config.TenantTableRegistry;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 租户表注册表结构测试，保证 schema 中纯租户表不会遗漏框架级隔离。
 */
class TenantTableRegistrySchemaTest {
    private static final Pattern CREATE_TABLE = Pattern.compile(
            "(?is)CREATE\\s+TABLE\\s+([a-zA-Z0-9_]+)\\s*\\((.*?)\\)\\s*(?:ENGINE|;)");

    /**
     * 验证所有 tenant_id 非空表均受保护或进入经过评审的引导表豁免集合。
     */
    @Test
    void shouldClassifyEveryRequiredTenantTableFromSchema() throws Exception {
        String schema = new String(Files.readAllBytes(Paths.get("src/main/resources/db/schema.sql")),
                StandardCharsets.UTF_8);
        Matcher matcher = CREATE_TABLE.matcher(schema);
        List<String> unclassified = new ArrayList<>();
        while (matcher.find()) {
            String tableName = matcher.group(1).toLowerCase(Locale.ROOT);
            String definition = matcher.group(2).toLowerCase(Locale.ROOT);
            if (!definition.matches("(?s).*tenant_id\\s+bigint\\s+not\\s+null.*")) {
                continue;
            }
            if (!TenantTableRegistry.isTenantScoped(tableName)
                    && !TenantTableRegistry.globalOrBootstrapTables().contains(tableName)) {
                unclassified.add(tableName);
            }
        }

        assertTrue(unclassified.isEmpty(), "存在未分类租户表: " + unclassified);
    }
}
