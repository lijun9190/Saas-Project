package com.aicode.saas;

import com.aicode.saas.service.LocalFileStorageService;
import com.aicode.saas.service.StorageProperties;
import com.aicode.saas.service.TenantFileStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 租户文件存储服务测试，验证本地 provider 的配置、路径边界和文件安全规则。
 */
class TenantFileStorageServiceTest {

    @TempDir
    Path tempDir;

    /**
     * 验证默认存储配置使用 local provider，并在 application.yml 中保留环境变量覆盖入口。
     */
    @Test
    void shouldExposeLocalStorageConfigurationAndEnvironmentRootOverride() throws Exception {
        StorageProperties properties = new StorageProperties();

        assertEquals("local", properties.getProvider());
        assertEquals("data/uploads", properties.getRootPath());
        assertTrue(properties.getMaxFileSizeBytes() > 0);
        assertTrue(properties.getTenantQuotaBytes() >= properties.getMaxFileSizeBytes());
        assertTrue(properties.getAllowedContentTypes().contains("application/pdf"));

        String applicationYaml = new String(Files.readAllBytes(Path.of("src/main/resources/application.yml")),
                StandardCharsets.UTF_8);
        assertTrue(applicationYaml.contains("${SAAS_STORAGE_ROOT:data/uploads}"));
        assertFalse(applicationYaml.contains("active: dev"), "默认配置不能激活 dev profile");
        assertTrue(applicationYaml.contains("provider: ${SAAS_STORAGE_PROVIDER:local}"));
    }

    /**
     * 验证存储键由后端按租户、对象和日期生成，且只包含相对路径片段。
     */
    @Test
    void shouldGenerateTenantScopedStorageKeyWithSafeFileName() {
        TenantFileStorageService service = new LocalFileStorageService(properties());

        String storageKey = service.generateStorageKey(88L, "customer", 501L,
                "..\\合同 2026.pdf", LocalDate.of(2026, 6, 2));

        assertTrue(storageKey.matches(
                "tenant/88/customer/501/2026/06/[0-9a-f\\-]{36}-合同_2026\\.pdf"));
        assertFalse(storageKey.contains(".."));
        assertFalse(storageKey.contains("\\"));
    }

    /**
     * 验证本地 provider 能按相对 storageKey 写入、读取、存在性检查和受控物理删除。
     */
    @Test
    void shouldWriteReadCheckAndDeleteFileWithinLocalRoot() throws Exception {
        TenantFileStorageService service = new LocalFileStorageService(properties());

        TenantFileStorageService.StoredFile stored = service.store(88L, "customer", 501L,
                "contract.pdf", "application/pdf",
                new ByteArrayInputStream("hello".getBytes(StandardCharsets.UTF_8)), 5L,
                LocalDate.of(2026, 6, 2));

        assertNotNull(stored.getStorageKey());
        assertTrue(service.exists(stored.getStorageKey()));
        assertEquals("hello", new String(service.read(stored.getStorageKey()).getBytes(), StandardCharsets.UTF_8));
        assertTrue(Files.exists(tempDir.resolve(stored.getStorageKey().replace("/", java.io.File.separator))));

        service.delete(stored.getStorageKey());

        assertFalse(service.exists(stored.getStorageKey()));
    }

    /**
     * 验证本地 provider 拒绝路径穿越、绝对路径和根目录外 storageKey。
     */
    @Test
    void shouldRejectPathTraversalStorageKeyWithoutLeakingAbsolutePath() {
        TenantFileStorageService service = new LocalFileStorageService(properties());

        IllegalArgumentException traversal = assertThrows(IllegalArgumentException.class,
                () -> service.read("tenant/88/customer/501/2026/06/../../secret.pdf"));
        IllegalArgumentException absolute = assertThrows(IllegalArgumentException.class,
                () -> service.exists(tempDir.resolve("secret.pdf").toString()));

        assertEquals("文件存储键不合法", traversal.getMessage());
        assertEquals("文件存储键不合法", absolute.getMessage());
        assertFalse(traversal.getMessage().contains(tempDir.toString()));
    }

    /**
     * 验证上传入口会校验文件名、大小、扩展名和 MIME 类型。
     */
    @Test
    void shouldValidateFileNameSizeExtensionAndContentTypeBeforeWriting() {
        TenantFileStorageService service = new LocalFileStorageService(properties());

        assertEquals("文件名不能为空", assertThrows(IllegalArgumentException.class,
                () -> service.store(88L, "customer", 501L, "../", "application/pdf",
                        stream("a"), 1L, LocalDate.of(2026, 6, 2))).getMessage());
        assertEquals("文件大小超过限制", assertThrows(IllegalArgumentException.class,
                () -> service.store(88L, "customer", 501L, "contract.pdf", "application/pdf",
                        stream("abcdef"), 6L, LocalDate.of(2026, 6, 2))).getMessage());
        assertEquals("文件类型不允许", assertThrows(IllegalArgumentException.class,
                () -> service.store(88L, "customer", 501L, "script.exe", "application/octet-stream",
                        stream("a"), 1L, LocalDate.of(2026, 6, 2))).getMessage());
        assertEquals("文件类型不允许", assertThrows(IllegalArgumentException.class,
                () -> service.store(88L, "customer", 501L, "contract.pdf", "text/html",
                        stream("a"), 1L, LocalDate.of(2026, 6, 2))).getMessage());
    }

    /**
     * 创建测试存储配置，限制根目录和文件大小以覆盖本地边界规则。
     */
    private StorageProperties properties() {
        StorageProperties properties = new StorageProperties();
        properties.setRootPath(tempDir.toString());
        properties.setMaxFileSizeBytes(5L);
        properties.setTenantQuotaBytes(1024L);
        properties.setAllowedContentTypes(Arrays.asList("application/pdf", "image/png", "text/plain"));
        properties.setAllowedExtensions(Arrays.asList("pdf", "png", "txt"));
        return properties;
    }

    /**
     * 将测试文本转换为输入流，避免测试直接依赖磁盘文件。
     */
    private ByteArrayInputStream stream(String value) {
        return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
    }
}
