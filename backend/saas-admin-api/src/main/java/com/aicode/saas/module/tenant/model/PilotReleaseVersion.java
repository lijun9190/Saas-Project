package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 试点版本发布记录模型，保存平台发布给试点租户的版本号、发布说明、回滚说明和适用租户范围。
 */
@TableName("platform_pilot_release_version")
public class PilotReleaseVersion {
    @TableId
    private Long id;
    private String versionNo;
    private LocalDate releaseDate;
    private String changeSummary;
    private String affectedModules;
    private String rollbackInstruction;
    private Long releasedByUserId;
    private String applicableTenantIds;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public PilotReleaseVersion() {
    }

    /**
     * 创建试点版本发布记录，发布内容已由服务层完成格式和敏感信息校验。
     */
    public PilotReleaseVersion(Long id, String versionNo, LocalDate releaseDate, String changeSummary,
                               String affectedModules, String rollbackInstruction, Long releasedByUserId,
                               String applicableTenantIds) {
        this.id = id;
        this.versionNo = versionNo;
        this.releaseDate = releaseDate;
        this.changeSummary = changeSummary;
        this.affectedModules = affectedModules;
        this.rollbackInstruction = rollbackInstruction;
        this.releasedByUserId = releasedByUserId;
        this.applicableTenantIds = applicableTenantIds;
        this.createdAt = LocalDateTime.now();
    }

    /**
     * 返回发布记录主键。
     */
    public Long getId() { return id; }

    /**
     * 返回版本号。
     */
    public String getVersionNo() { return versionNo; }

    /**
     * 返回发布日期。
     */
    public LocalDate getReleaseDate() { return releaseDate; }

    /**
     * 返回变更摘要。
     */
    public String getChangeSummary() { return changeSummary; }

    /**
     * 返回影响模块。
     */
    public String getAffectedModules() { return affectedModules; }

    /**
     * 返回回滚说明。
     */
    public String getRollbackInstruction() { return rollbackInstruction; }

    /**
     * 返回发布人用户编号。
     */
    public Long getReleasedByUserId() { return releasedByUserId; }

    /**
     * 返回适用租户编号列表。
     */
    public String getApplicableTenantIds() { return applicableTenantIds; }

    /**
     * 返回记录创建时间。
     */
    public LocalDateTime getCreatedAt() { return createdAt; }
}
