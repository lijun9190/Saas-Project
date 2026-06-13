package com.aicode.saas;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * P3 数据库迁移策略测试，验证版本序列、启动门禁和禁止清库边界。
 */
class P3MigrationPolicyTest {

    /**
     * 验证迁移版本连续且无重复，避免发布时出现缺号或顺序歧义。
     */
    @Test
    void shouldKeepFlywayVersionsContinuousAndUnique() throws IOException {
        Path migrationDir = projectRoot().resolve("src/main/resources/db/migration");
        List<Integer> versions = Files.list(migrationDir)
                .filter(path -> path.getFileName().toString().matches("V\\d+__[A-Za-z0-9_]+\\.sql"))
                .map(path -> path.getFileName().toString())
                .map(name -> Integer.parseInt(name.substring(1, name.indexOf("__"))))
                .sorted()
                .collect(Collectors.toList());

        assertEquals(java.util.Arrays.asList(1, 2, 3, 4, 5), versions);
        assertEquals(versions.size(), versions.stream().distinct().count());
    }

    /**
     * 验证启动配置保留 dev 默认环境，并启用校验、存量基线和禁止 clean。
     */
    @Test
    void shouldEnableSafeFlywayStartupPolicy() throws IOException {
        String application = read(projectRoot().resolve("src/main/resources/application.yml"));

        assertTrue(application.contains("active: dev"));
        assertTrue(application.contains("baseline-on-migrate: true"));
        assertTrue(application.contains("validate-on-migrate: true"));
        assertTrue(application.contains("clean-disabled: true"));
        assertTrue(application.contains("classpath:db/migration"));
    }

    /**
     * 验证并发迁移只做向前增量，不包含清库、删表或截断数据等破坏性语句。
     */
    @Test
    void shouldKeepP3MigrationsForwardOnly() throws IOException {
        Path migrationDir = projectRoot().resolve("src/main/resources/db/migration");
        String migrations = Files.list(migrationDir)
                .filter(path -> path.getFileName().toString().matches("V[2-9][0-9]*__.*\\.sql"))
                .map(path -> {
                    try {
                        return read(path).toLowerCase();
                    } catch (IOException ex) {
                        throw new IllegalStateException(ex);
                    }
                })
                .collect(Collectors.joining("\n"));

        assertFalse(migrations.contains("drop database"));
        assertFalse(migrations.contains("drop table"));
        assertFalse(migrations.contains("truncate table"));
        assertTrue(migrations.contains("concurrency_version"));
        assertTrue(migrations.contains("system_background_task"));
    }

    private Path projectRoot() {
        return Paths.get(System.getProperty("basedir")).toAbsolutePath().normalize();
    }

    private String read(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }
}
