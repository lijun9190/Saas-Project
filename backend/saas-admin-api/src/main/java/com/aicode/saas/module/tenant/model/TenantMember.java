package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 企业成员模型，记录用户在某个租户内的角色和启停状态。
 */
@TableName("tenant_member")
public class TenantMember {
    @TableId
    private Long id;
    private Long tenantId;
    private Long userId;
    private String roleCode;
    private Long departmentId;
    private String status;
    private LocalDateTime joinedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 tenant_member 表时由框架填充字段。
     */
    public TenantMember() {
    }

    /**
     * 创建成员关系，用角色编码控制企业内菜单、按钮和数据访问范围。
     */
    public TenantMember(Long id, Long tenantId, Long userId, String roleCode) {
        this.id = id;
        this.tenantId = tenantId;
        this.userId = userId;
        this.roleCode = roleCode;
        this.status = "active";
        this.joinedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getUserId() { return userId; }
    public String getRoleCode() { return roleCode; }
    public Long getDepartmentId() { return departmentId; }
    public String getStatus() { return status; }
    public LocalDateTime getJoinedAt() { return joinedAt; }

    /**
     * 调整成员启停状态，供租户后台成员管理真实更新 tenant_member 使用。
     */
    public void changeStatus(String status) {
        this.status = status;
    }

    /**
     * 调整成员在企业内的角色，后续 RBAC 会基于该角色编码计算权限。
     */
    public void changeRole(String roleCode) {
        this.roleCode = roleCode;
    }

    /**
     * 调整成员所属部门，成员归属必须由租户组织服务校验部门边界后调用。
     */
    public void assignDepartment(Long departmentId) {
        this.departmentId = departmentId;
    }
}
