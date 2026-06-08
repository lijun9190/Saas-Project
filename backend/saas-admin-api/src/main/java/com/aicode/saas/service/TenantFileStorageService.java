package com.aicode.saas.service;

import java.io.InputStream;
import java.time.LocalDate;

/**
 * 租户文件存储服务接口，业务层只依赖相对 storageKey 读写文件。
 */
public interface TenantFileStorageService {

    /**
     * 生成服务端可信 storageKey，前端不得传入磁盘路径或决定租户目录。
     */
    String generateStorageKey(Long tenantId, String objectType, Long objectId,
                              String originalFileName, LocalDate date);

    /**
     * 写入文件并返回相对 storageKey 和安全文件名。
     */
    StoredFile store(Long tenantId, String objectType, Long objectId,
                     String originalFileName, String contentType, InputStream inputStream,
                     long fileSize, LocalDate date);

    /**
     * 按已保存的相对 storageKey 读取文件内容。
     */
    StoredFileContent read(String storageKey);

    /**
     * 按已保存的相对 storageKey 打开文件流，调用方负责关闭输入流。
     */
    StoredFileStream open(String storageKey);

    /**
     * 判断已保存的相对 storageKey 是否存在。
     */
    boolean exists(String storageKey);

    /**
     * 受控物理删除文件，业务层默认应先完成附件元数据软删除。
     */
    void delete(String storageKey);

    /**
     * 已写入文件的稳定返回值，不包含本地绝对路径。
     */
    class StoredFile {
        private final String storageKey;
        private final String fileName;
        private final String contentType;
        private final long fileSize;

        /**
         * 构造存储结果，只暴露业务需要的相对键和文件元数据。
         */
        public StoredFile(String storageKey, String fileName, String contentType, long fileSize) {
            this.storageKey = storageKey;
            this.fileName = fileName;
            this.contentType = contentType;
            this.fileSize = fileSize;
        }

        /**
         * 返回相对 storageKey，数据库不得保存绝对磁盘路径。
         */
        public String getStorageKey() {
            return storageKey;
        }

        /**
         * 返回清洗后的文件名。
         */
        public String getFileName() {
            return fileName;
        }

        /**
         * 返回服务端根据真实内容判定后的安全 MIME 类型。
         */
        public String getContentType() {
            return contentType;
        }

        /**
         * 返回写入文件大小。
         */
        public long getFileSize() {
            return fileSize;
        }
    }

    /**
     * 文件读取结果，只包含内容和下载所需元数据。
     */
    class StoredFileContent {
        private final byte[] bytes;
        private final String contentType;

        /**
         * 构造读取结果，避免向调用方泄露本地文件路径。
         */
        public StoredFileContent(byte[] bytes, String contentType) {
            this.bytes = bytes;
            this.contentType = contentType;
        }

        /**
         * 返回文件字节内容。
         */
        public byte[] getBytes() {
            return bytes;
        }

        /**
         * 返回文件 MIME 类型，当前本地读取无法确认时可为空。
         */
        public String getContentType() {
            return contentType;
        }
    }

    /**
     * 文件流式读取结果，用于控制器边读边写下载响应。
     */
    class StoredFileStream {
        private final InputStream inputStream;
        private final long fileSize;

        /**
         * 构造文件流结果，只暴露流和大小，不暴露本地绝对路径。
         */
        public StoredFileStream(InputStream inputStream, long fileSize) {
            this.inputStream = inputStream;
            this.fileSize = fileSize;
        }

        /**
         * 返回文件输入流，调用方写出响应后必须关闭。
         */
        public InputStream getInputStream() {
            return inputStream;
        }

        /**
         * 返回当前文件大小，用于设置下载响应 Content-Length。
         */
        public long getFileSize() {
            return fileSize;
        }
    }
}
