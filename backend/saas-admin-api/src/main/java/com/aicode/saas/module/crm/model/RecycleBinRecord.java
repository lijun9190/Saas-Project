package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 回收站记录模型，保存软删除对象的恢复线索和删除原因。
 */
@TableName("crm_recycle_bin_record")
public class RecycleBinRecord {
    @TableId
    private Long id;
    private Long tenantId;
    private String objectType;
    private Long objectId;
    private String snapshotJson;
    private String status;
    private Long deletedBy;
    private Long restoredBy;
    private LocalDateTime deletedAt;
    private LocalDateTime restoredAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public RecycleBinRecord() {
    }

    /**
     * 创建回收站记录，业务对象本身不被物理删除，恢复时依赖该记录定位对象。
     */
    public RecycleBinRecord(Long id, Long tenantId, String objectType, Long objectId,
                            String snapshotJson, Long deletedBy) {
        this.id = id;
        this.tenantId = tenantId;
        this.objectType = objectType;
        this.objectId = objectId;
        this.snapshotJson = snapshotJson;
        this.status = "deleted";
        this.deletedBy = deletedBy;
        this.deletedAt = LocalDateTime.now();
    }

    /**
     * 标记回收站记录已恢复，保留恢复操作人和时间。
     */
    public void markRestored(Long actorUserId) {
        this.status = "restored";
        this.restoredBy = actorUserId;
        this.restoredAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getObjectType() { return objectType; }
    public Long getObjectId() { return objectId; }
    public String getSnapshotJson() { return snapshotJson; }
    public String getStatus() { return status; }
    public Long getDeletedBy() { return deletedBy; }
    public Long getRestoredBy() { return restoredBy; }
    public LocalDateTime getDeletedAt() { return deletedAt; }
    public LocalDateTime getRestoredAt() { return restoredAt; }
}
