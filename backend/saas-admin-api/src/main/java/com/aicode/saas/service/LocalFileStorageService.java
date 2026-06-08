package com.aicode.saas.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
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
    private static final String APPLICATION_OCTET_STREAM = "application/octet-stream";
    private static final int DETECTION_HEADER_LIMIT = 8192;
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
        Path temporary = null;
        try {
            Files.createDirectories(target.getParent());
            temporary = Files.createTempFile(target.getParent(), ".upload-", ".tmp");
            StreamedUpload upload = writeInput(inputStream, fileSize, temporary);
            String safeContentType = detectSafeContentType(safeFileName, upload.getHeaderBytes());
            validateDetectedContentType(safeContentType);
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            temporary = null;
            return new StoredFile(storageKey, safeFileName, safeContentType, upload.getFileSize());
        } catch (IOException ex) {
            throw new IllegalStateException("文件写入失败，请稍后重试", ex);
        } finally {
            deleteTemporaryFile(temporary);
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
     * 按相对 storageKey 打开文件流，下载响应可边读边写而不把文件全量放入内存。
     */
    @Override
    public StoredFileStream open(String storageKey) {
        Path target = resolveStorageKey(storageKey);
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            throw new IllegalArgumentException("文件不存在");
        }
        try {
            return new StoredFileStream(Files.newInputStream(target), Files.size(target));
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
     * 校验服务端识别出的真实 MIME，未知类型统一降级为下载附件类型。
     */
    private void validateDetectedContentType(String safeContentType) {
        if (!APPLICATION_OCTET_STREAM.equals(safeContentType)
                && !properties.getAllowedContentTypes().contains(safeContentType)) {
            throw new IllegalArgumentException("文件类型不允许");
        }
    }

    /**
     * 基于文件头和安全文本特征识别 MIME，避免保存前端可伪造的声明类型。
     */
    private String detectSafeContentType(String safeFileName, byte[] bytes) {
        String extension = extensionOf(safeFileName);
        if (hasPrefix(bytes, 0x25, 0x50, 0x44, 0x46, 0x2D)) {
            return "application/pdf";
        }
        if (hasPrefix(bytes, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return "image/png";
        }
        if (hasPrefix(bytes, 0xFF, 0xD8, 0xFF)) {
            return "image/jpeg";
        }
        if (hasPrefix(bytes, 0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1)) {
            return legacyOfficeContentType(extension);
        }
        if (hasPrefix(bytes, 0x50, 0x4B, 0x03, 0x04)) {
            return openXmlContentType(extension);
        }
        if (isPlainUtf8Text(bytes)) {
            return "text/plain";
        }
        return APPLICATION_OCTET_STREAM;
    }

    /**
     * 从安全文件名中提取小写扩展名，缺失扩展名时返回空字符串。
     */
    private String extensionOf(String safeFileName) {
        int dot = safeFileName.lastIndexOf('.');
        return dot < 0 ? "" : safeFileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * 根据二进制文件头判断是否匹配指定签名。
     */
    private boolean hasPrefix(byte[] bytes, int... signature) {
        if (bytes == null || bytes.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((bytes[i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * 旧版 Office 复合文档共用魔数，只能结合扩展名落到允许的安全 MIME。
     */
    private String legacyOfficeContentType(String extension) {
        if ("doc".equals(extension)) {
            return "application/msword";
        }
        if ("xls".equals(extension)) {
            return "application/vnd.ms-excel";
        }
        return APPLICATION_OCTET_STREAM;
    }

    /**
     * OOXML 文档底层是 ZIP，当前阶段结合扩展名区分 Word 和 Excel 文件。
     */
    private String openXmlContentType(String extension) {
        if ("docx".equals(extension)) {
            return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        }
        if ("xlsx".equals(extension)) {
            return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        }
        return APPLICATION_OCTET_STREAM;
    }

    /**
     * 识别可安全按纯文本处理的 UTF-8 内容，拒绝控制字符和乱码字节。
     */
    private boolean isPlainUtf8Text(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return false;
        }
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException ex) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.isISOControl(ch) && ch != '\r' && ch != '\n' && ch != '\t' && ch != '\f') {
                return false;
            }
        }
        return true;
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
     * 将上传流写入临时文件并保留头部样本，避免上传内容全量进入堆内存。
     */
    private StreamedUpload writeInput(InputStream inputStream, long declaredSize, Path temporary) throws IOException {
        if (inputStream == null) {
            throw new IllegalArgumentException("文件内容不能为空");
        }
        ByteArrayOutputStream header = new ByteArrayOutputStream(Math.min(DETECTION_HEADER_LIMIT,
                (int) Math.max(0L, Math.min(declaredSize, DETECTION_HEADER_LIMIT))));
        byte[] buffer = new byte[8192];
        long total = 0L;
        int read;
        try (OutputStream output = Files.newOutputStream(temporary)) {
            while ((read = inputStream.read(buffer)) != -1) {
                total += read;
                if (total > properties.getMaxFileSizeBytes()) {
                    throw new IllegalArgumentException("文件大小超过限制");
                }
                int remainingHeaderBytes = DETECTION_HEADER_LIMIT - header.size();
                if (remainingHeaderBytes > 0) {
                    header.write(buffer, 0, Math.min(read, remainingHeaderBytes));
                }
                output.write(buffer, 0, read);
            }
        }
        if (declaredSize != total) {
            throw new IllegalArgumentException("文件大小不一致");
        }
        return new StreamedUpload(header.toByteArray(), total);
    }

    /**
     * 清理失败上传残留的临时文件，避免目标目录长期堆积不完整内容。
     */
    private void deleteTemporaryFile(Path temporary) {
        if (temporary == null) {
            return;
        }
        try {
            Files.deleteIfExists(temporary);
        } catch (IOException ignored) {
            // 临时文件清理失败不覆盖主异常，后续运维可按 .upload-* 名称巡检。
        }
    }

    /**
     * 校验编号类参数必须为正数，避免生成无效租户或对象目录。
     */
    private void requirePositive(Long value, String message) {
        if (value == null || value <= 0) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 上传流写盘后的检测样本和真实大小，供后续 MIME 识别与元数据保存使用。
     */
    private static class StreamedUpload {
        private final byte[] headerBytes;
        private final long fileSize;

        /**
         * 保存上传头部样本和真实写入大小，不保留完整文件字节。
         */
        private StreamedUpload(byte[] headerBytes, long fileSize) {
            this.headerBytes = headerBytes;
            this.fileSize = fileSize;
        }

        /**
         * 返回用于 MIME 识别的头部样本。
         */
        private byte[] getHeaderBytes() {
            return headerBytes;
        }

        /**
         * 返回从上传流实际写入的字节数。
         */
        private long getFileSize() {
            return fileSize;
        }
    }
}
