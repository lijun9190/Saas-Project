package com.aicode.saas.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 本地文件存储 provider，负责把相对 storageKey 映射到受控根目录下的真实文件。
 */
@Service
@ConditionalOnProperty(prefix = "saas.storage", name = "provider", havingValue = "local", matchIfMissing = true)
public class LocalFileStorageService implements TenantFileStorageService {
    private static final Pattern SAFE_OBJECT_TYPE = Pattern.compile("[a-zA-Z0-9_-]+");
    private final StorageProperties properties;

    /**
     * 注入存储配置，本地 provider 所有路径都以配置根目录为边界。
     */
    @Autowired
    public LocalFileStorageService(StorageProperties properties) {
        this.properties = properties;
    }

    /**
     * 按租户、对象和月份生成相对 storageKey，并清洗原始文件名。
     */
    @Override
    public String generateStorageKey(Long tenantId, String objectType, Long objectId,
                                     String originalFileName, LocalDate date) {
        requirePositive(tenantId, "租户编号不能为空");
        requirePositive(objectId, "对象编号不能为空");
        String normalizedObjectType = safeObjectType(objectType);
        LocalDate storageDate = date == null ? LocalDate.now() : date;
        String safeFileName = sanitizeFileName(originalFileName);
        return "tenant/" + tenantId + "/" + normalizedObjectType + "/" + objectId + "/"
                + storageDate.getYear() + "/" + String.format("%02d", storageDate.getMonthValue())
                + "/" + UUID.randomUUID() + "-" + safeFileName;
    }

    /**
     * 校验文件元数据和路径边界后写入本地磁盘。
     */
    @Override
    public StoredFile store(Long tenantId, String objectType, Long objectId,
                            String originalFileName, String contentType, InputStream inputStream,
                            long fileSize, LocalDate date) {
        String safeFileName = sanitizeFileName(originalFileName);
        validateSize(fileSize);
        validateFileType(safeFileName, contentType);
        String storageKey = generateStorageKey(tenantId, objectType, objectId, safeFileName, date);
        Path target = resolveStorageKey(storageKey);
        try {
            Files.createDirectories(target.getParent());
            byte[] bytes = readInput(inputStream, fileSize);
            Files.write(target, bytes);
            return new StoredFile(storageKey, safeFileName, contentType, bytes.length);
        } catch (IOException ex) {
            throw new IllegalStateException("文件写入失败，请稍后重试", ex);
        }
    }

    /**
     * 按相对 storageKey 读取文件，拒绝任何路径穿越或绝对路径。
     */
    @Override
    public StoredFileContent read(String storageKey) {
        Path target = resolveStorageKey(storageKey);
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            throw new IllegalArgumentException("文件不存在");
        }
        try {
            return new StoredFileContent(Files.readAllBytes(target), null);
        } catch (IOException ex) {
            throw new IllegalStateException("文件读取失败，请稍后重试", ex);
        }
    }

    /**
     * 按相对 storageKey 检查文件存在性，非法 storageKey 直接返回稳定业务错误。
     */
    @Override
    public boolean exists(String storageKey) {
        Path target = resolveStorageKey(storageKey);
        return Files.exists(target) && Files.isRegularFile(target);
    }

    /**
     * 受控删除根目录下文件，路径校验失败时不执行任何删除动作。
     */
    @Override
    public void delete(String storageKey) {
        Path target = resolveStorageKey(storageKey);
        try {
            Files.deleteIfExists(target);
        } catch (IOException ex) {
            throw new IllegalStateException("文件删除失败，请稍后重试", ex);
        }
    }

    /**
     * 清洗原始文件名，移除路径、控制字符和危险片段。
     */
    private String sanitizeFileName(String originalFileName) {
        if (originalFileName == null) {
            throw new IllegalArgumentException("文件名不能为空");
        }
        String normalized = originalFileName.replace('\\', '/');
        int lastSeparator = normalized.lastIndexOf('/');
        if (lastSeparator >= 0) {
            normalized = normalized.substring(lastSeparator + 1);
        }
        String safe = normalized.replaceAll("[\\p{Cntrl}]", "")
                .replace("..", "")
                .trim()
                .replaceAll("\\s+", "_")
                .replaceAll("[/\\\\:*?\"<>|]", "_");
        if (safe.isEmpty() || ".".equals(safe) || "..".equals(safe)) {
            throw new IllegalArgumentException("文件名不能为空");
        }
        return safe;
    }

    /**
     * 校验对象类型只包含路径安全字符，避免业务对象类型参与路径穿越。
     */
    private String safeObjectType(String objectType) {
        if (objectType == null || !SAFE_OBJECT_TYPE.matcher(objectType).matches()) {
            throw new IllegalArgumentException("对象类型不合法");
        }
        return objectType;
    }

    /**
     * 校验单文件大小，超限时不读取输入流也不写入磁盘。
     */
    private void validateSize(long fileSize) {
        if (fileSize < 0) {
            throw new IllegalArgumentException("文件大小不能小于 0");
        }
        if (fileSize > properties.getMaxFileSizeBytes()) {
            throw new IllegalArgumentException("文件大小超过限制");
        }
    }

    /**
     * 校验扩展名和 MIME 类型都在白名单内，避免仅靠前端声明决定文件类型。
     */
    private void validateFileType(String safeFileName, String contentType) {
        int dot = safeFileName.lastIndexOf('.');
        String extension = dot < 0 ? "" : safeFileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (extension.isEmpty() || !properties.getAllowedExtensions().contains(extension)
                || contentType == null || !properties.getAllowedContentTypes().contains(contentType)) {
            throw new IllegalArgumentException("文件类型不允许");
        }
    }

    /**
     * 将相对 storageKey 解析为本地路径，并确认最终路径仍位于根目录内。
     */
    private Path resolveStorageKey(String storageKey) {
        if (storageKey == null || storageKey.trim().isEmpty()
                || storageKey.contains("\\") || storageKey.contains("..")) {
            throw new IllegalArgumentException("文件存储键不合法");
        }
        Path relative = Paths.get(storageKey);
        if (relative.isAbsolute()) {
            throw new IllegalArgumentException("文件存储键不合法");
        }
        Path root = storageRoot();
        Path target = root.resolve(relative).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("文件存储键不合法");
        }
        return target;
    }

    /**
     * 返回规范化本地根目录，错误信息不得暴露该绝对路径。
     */
    private Path storageRoot() {
        return Paths.get(properties.getRootPath()).toAbsolutePath().normalize();
    }

    /**
     * 读取上传流并二次校验真实字节数，避免声明大小与实际内容不一致。
     */
    private byte[] readInput(InputStream inputStream, long declaredSize) throws IOException {
        if (inputStream == null) {
            throw new IllegalArgumentException("文件内容不能为空");
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long total = 0L;
        int read;
        while ((read = inputStream.read(buffer)) != -1) {
            total += read;
            if (total > properties.getMaxFileSizeBytes()) {
                throw new IllegalArgumentException("文件大小超过限制");
            }
            output.write(buffer, 0, read);
        }
        if (declaredSize != total) {
            throw new IllegalArgumentException("文件大小不一致");
        }
        return output.toByteArray();
    }

    /**
     * 校验编号类参数必须为正数，避免生成无效租户或对象目录。
     */
    private void requirePositive(Long value, String message) {
        if (value == null || value <= 0) {
            throw new IllegalArgumentException(message);
        }
    }
}
