package com.aicode.saas.module.rbac.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 权限模型，定义系统可授予的菜单、按钮和业务动作权限编码。
 */
@TableName("sys_permission")
public class Permission {
    @TableId
    private Long id;
    private String permissionCode;
    private String permissionName;
    private String permissionGroup;
    private String status;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 sys_permission 表时由框架填充字段。
     */
    public Permission() {
    }

    /**
     * 创建权限定义，权限编码是后续前后端校验的稳定契约。
     */
    public Permission(Long id, String permissionCode, String permissionName, String permissionGroup) {
        this.id = id;
        this.permissionCode = permissionCode;
        this.permissionName = permissionName;
        this.permissionGroup = permissionGroup;
        this.status = "active";
    }

    /**
     * 更新权限字典展示信息和状态，复用现有权限分组列承载运营侧描述，不新增表结构。
     */
    public void changeDefinition(String permissionName, String permissionGroup, String status) {
        this.permissionName = permissionName;
        this.permissionGroup = permissionGroup;
        this.status = status;
    }

    public Long getId() { return id; }
    public String getPermissionCode() { return permissionCode; }
    public String getPermissionName() { return permissionName; }
    public String getPermissionGroup() { return permissionGroup; }
    public String getStatus() { return status; }
}
