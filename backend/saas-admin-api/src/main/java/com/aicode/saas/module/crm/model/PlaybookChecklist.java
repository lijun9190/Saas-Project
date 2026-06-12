package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * Playbook 检查项模型，定义阶段推进、报价确认、续约处理和工单关闭前的站内检查要求。
 */
@TableName("crm_playbook_checklist")
public class PlaybookChecklist {
    @TableId
    private Long id;
    private Long tenantId;
    private String checklistCode;
    private String sceneType;
    private String title;
    private String description;
    private String applicableStages;
    private String applicableRoles;
    private Boolean requiredFlag;
    private String defaultOwnerRole;
    private Integer dueDays;
    private Boolean enabled;
    private Integer versionNo;
    private Integer sortOrder;
    private Long createdByUserId;
    private Long updatedByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public PlaybookChecklist() {
    }

    /**
     * 创建检查项定义，默认启用并从首版开始。
     */
    public PlaybookChecklist(Long id, Long tenantId, String checklistCode, String sceneType, String title,
                             String description, String applicableStages, String applicableRoles,
                             Boolean requiredFlag, String defaultOwnerRole, Integer dueDays,
                             Integer sortOrder, Long actorUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.checklistCode = checklistCode;
        this.sceneType = sceneType;
        this.title = title;
        this.description = description;
        this.applicableStages = applicableStages;
        this.applicableRoles = applicableRoles;
        this.requiredFlag = Boolean.TRUE.equals(requiredFlag);
        this.defaultOwnerRole = defaultOwnerRole;
        this.dueDays = dueDays == null ? 0 : dueDays;
        this.enabled = true;
        this.versionNo = 1;
        this.sortOrder = sortOrder == null ? 0 : sortOrder;
        this.createdByUserId = actorUserId;
        this.updatedByUserId = actorUserId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 更新检查项口径并递增版本。
     */
    public void update(String sceneType, String title, String description, String applicableStages,
                       String applicableRoles, Boolean requiredFlag, String defaultOwnerRole,
                       Integer dueDays, Integer sortOrder, Long actorUserId) {
        this.sceneType = sceneType;
        this.title = title;
        this.description = description;
        this.applicableStages = applicableStages;
        this.applicableRoles = applicableRoles;
        this.requiredFlag = Boolean.TRUE.equals(requiredFlag);
        this.defaultOwnerRole = defaultOwnerRole;
        this.dueDays = dueDays == null ? 0 : dueDays;
        this.sortOrder = sortOrder == null ? 0 : sortOrder;
        this.versionNo = this.versionNo == null ? 1 : this.versionNo + 1;
        this.updatedByUserId = actorUserId;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 调整检查项启停状态，历史执行记录继续保留。
     */
    public void changeEnabled(boolean enabled, Long actorUserId) {
        this.enabled = enabled;
        this.updatedByUserId = actorUserId;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getChecklistCode() { return checklistCode; }
    public String getSceneType() { return sceneType; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getApplicableStages() { return applicableStages; }
    public String getApplicableRoles() { return applicableRoles; }
    public Boolean getRequiredFlag() { return requiredFlag; }
    public String getDefaultOwnerRole() { return defaultOwnerRole; }
    public Integer getDueDays() { return dueDays; }
    public Boolean getEnabled() { return enabled; }
    public Integer getVersionNo() { return versionNo; }
    public Integer getSortOrder() { return sortOrder; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public Long getUpdatedByUserId() { return updatedByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
