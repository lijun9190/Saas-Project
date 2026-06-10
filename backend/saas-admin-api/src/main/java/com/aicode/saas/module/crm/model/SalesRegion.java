package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 销售区域模型，保存租户内区域编码、负责人和启停状态，为后续分配规则提供区域边界。
 */
@TableName("crm_sales_region")
public class SalesRegion {
    @TableId
    private Long id;
    private Long tenantId;
    private String regionCode;
    private String regionName;
    private Long ownerUserId;
    private String status;
    private String remark;
    private Long createdByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询销售区域时由框架填充字段。
     */
    public SalesRegion() {
    }

    /**
     * 创建销售区域基础资料，状态默认启用，后续服务层负责租户、编码唯一和成员权限校验。
     */
    public SalesRegion(Long id, Long tenantId, String regionCode, String regionName, Long ownerUserId,
                       Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.regionCode = regionCode;
        this.regionName = regionName;
        this.ownerUserId = ownerUserId;
        this.createdByUserId = createdByUserId;
        this.status = "active";
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 更新销售区域基础资料，服务层会先确认区域仍属于当前租户并记录审计。
     */
    public void updateProfile(String regionName, Long ownerUserId, String remark) {
        this.regionName = regionName;
        this.ownerUserId = ownerUserId;
        this.remark = remark;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 切换销售区域启停状态，停用后由后续规则服务排除对应队列和成员。
     */
    public void changeStatus(String status) {
        this.status = status;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getRegionCode() { return regionCode; }
    public String getRegionName() { return regionName; }
    public Long getOwnerUserId() { return ownerUserId; }
    public String getStatus() { return status; }
    public String getRemark() { return remark; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
