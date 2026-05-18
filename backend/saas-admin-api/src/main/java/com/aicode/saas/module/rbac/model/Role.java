package com.aicode.saas.module.rbac.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 角色模型，记录租户角色和平台角色的基础定义，后续菜单和按钮权限都从角色扩展。
 */
@TableName("sys_role")
public class Role {
    @TableId
    private Long id;
    private String roleCode;
    private String roleName;
    private String roleScope;
    private Integer builtIn;
    private String status;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 sys_role 表时由框架填充字段。
     */
    public Role() {
    }

    /**
     * 创建角色定义，scope 用于区分租户后台和平台后台角色。
     */
    public Role(Long id, String roleCode, String roleName, String roleScope) {
        this.id = id;
        this.roleCode = roleCode;
        this.roleName = roleName;
        this.roleScope = roleScope;
        this.builtIn = 1;
        this.status = "active";
    }

    public Long getId() { return id; }
    public String getRoleCode() { return roleCode; }
    public String getRoleName() { return roleName; }
    public String getRoleScope() { return roleScope; }
    public Integer getBuiltIn() { return builtIn; }
    public String getStatus() { return status; }
}
