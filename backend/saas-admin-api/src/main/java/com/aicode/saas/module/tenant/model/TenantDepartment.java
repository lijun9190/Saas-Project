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
    private String status;
    private LocalDateTime createdAt;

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
        this.status = "active";
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getParentId() { return parentId; }
    public String getDepartmentName() { return departmentName; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
