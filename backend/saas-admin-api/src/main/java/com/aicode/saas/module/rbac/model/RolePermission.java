package com.aicode.saas.module.rbac.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 角色权限关系模型，记录某个角色在指定后台范围内拥有的权限编码。
 */
@TableName("sys_role_permission")
public class RolePermission {
    @TableId
    private Long id;
    private String roleCode;
    private String roleScope;
    private String permissionCode;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 sys_role_permission 表时由框架填充字段。
     */
    public RolePermission() {
    }

    /**
     * 创建角色权限关系，scope 避免租户角色和平台角色的同名编码互相干扰。
     */
    public RolePermission(Long id, String roleCode, String roleScope, String permissionCode) {
        this.id = id;
        this.roleCode = roleCode;
        this.roleScope = roleScope;
        this.permissionCode = permissionCode;
    }

    public Long getId() { return id; }
    public String getRoleCode() { return roleCode; }
    public String getRoleScope() { return roleScope; }
    public String getPermissionCode() { return permissionCode; }
}
