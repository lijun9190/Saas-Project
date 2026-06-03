package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户部门模型，记录企业内部团队层级供成员归属和后续数据权限使用。
 */
@TableName("tenant_department")
public class TenantDepartment {
    @TableId
    private Long id;
    private Long tenantId;
    private Long parentId;
    private String departmentName;
    private Long managerUserId;
    private Integer sortOrder;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询部门树时由框架填充字段。
     */
    public TenantDepartment() {
    }

    /**
     * 创建租户部门，租户编号必须来自服务端登录态。
     */
    public TenantDepartment(Long id, Long tenantId, Long parentId, String departmentName) {
        this.id = id;
        this.tenantId = tenantId;
        this.parentId = parentId;
        this.departmentName = departmentName;
        this.sortOrder = 0;
        this.status = "active";
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getParentId() { return parentId; }
    public String getDepartmentName() { return departmentName; }
    public Long getManagerUserId() { return managerUserId; }
    public Integer getSortOrder() { return sortOrder == null ? 0 : sortOrder; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }

    /**
     * 测试或持久化回填部门主键，避免服务返回空主键影响后续树形展示。
     */
    public void assignIdForTest(Long id) {
        this.id = id;
    }

    /**
     * 设置部门负责人，负责人只作为组织视图和数据范围计算辅助，不替代成员角色权限。
     */
    public void assignManager(Long managerUserId) {
        this.managerUserId = managerUserId;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 设置部门排序号，前端树形组织按该字段稳定排序。
     */
    public void changeSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder == null ? 0 : sortOrder;
        this.updatedAt = LocalDateTime.now();
    }
}
