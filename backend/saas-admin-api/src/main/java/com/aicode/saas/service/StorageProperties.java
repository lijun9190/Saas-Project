package com.aicode.saas.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 文件存储配置，集中定义 provider、本地根目录、容量和允许文件类型。
 */
@Component
@ConfigurationProperties(prefix = "saas.storage")
public class StorageProperties {
    private String provider = "local";
    private String rootPath = "data/uploads";
    private long maxFileSizeBytes = 10L * 1024L * 1024L;
    private long tenantQuotaBytes = 1024L * 1024L * 1024L;
    private List<String> allowedContentTypes = new ArrayList<>(Arrays.asList(
            "application/pdf",
            "image/jpeg",
            "image/png",
            "text/plain",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    ));
    private List<String> allowedExtensions = new ArrayList<>(Arrays.asList(
            "pdf", "jpg", "jpeg", "png", "txt", "doc", "docx", "xls", "xlsx"
    ));

    /**
     * 返回当前启用的存储 provider，当前阶段默认仅启用 local。
     */
    public String getProvider() {
        return provider;
    }

    /**
     * 设置存储 provider，后续迁移对象存储时可复用同一配置入口。
     */
    public void setProvider(String provider) {
        this.provider = provider;
    }

    /**
     * 返回本地存储根目录，数据库只保存该目录下的相对 storageKey。
     */
    public String getRootPath() {
        return rootPath;
    }

    /**
     * 设置本地存储根目录，生产环境应通过 SAAS_STORAGE_ROOT 显式覆盖。
     */
    public void setRootPath(String rootPath) {
        this.rootPath = rootPath;
    }

    /**
     * 返回单文件大小限制，上传前先按声明大小拦截超限文件。
     */
    public long getMaxFileSizeBytes() {
        return maxFileSizeBytes;
    }

    /**
     * 设置单文件大小限制。
     */
    public void setMaxFileSizeBytes(long maxFileSizeBytes) {
        this.maxFileSizeBytes = maxFileSizeBytes;
    }

    /**
     * 返回租户容量限制，后续附件元数据统计会复用该配置。
     */
    public long getTenantQuotaBytes() {
        return tenantQuotaBytes;
    }

    /**
     * 设置租户容量限制。
     */
    public void setTenantQuotaBytes(long tenantQuotaBytes) {
        this.tenantQuotaBytes = tenantQuotaBytes;
    }

    /**
     * 返回允许上传的 MIME 类型白名单。
     */
    public List<String> getAllowedContentTypes() {
        return allowedContentTypes;
    }

    /**
     * 设置允许上传的 MIME 类型白名单。
     */
    public void setAllowedContentTypes(List<String> allowedContentTypes) {
        this.allowedContentTypes = allowedContentTypes == null ? new ArrayList<>() : allowedContentTypes;
    }

    /**
     * 返回允许上传的扩展名白名单。
     */
    public List<String> getAllowedExtensions() {
        return allowedExtensions;
    }

    /**
     * 设置允许上传的扩展名白名单。
     */
    public void setAllowedExtensions(List<String> allowedExtensions) {
        this.allowedExtensions = allowedExtensions == null ? new ArrayList<>() : allowedExtensions;
    }
}
