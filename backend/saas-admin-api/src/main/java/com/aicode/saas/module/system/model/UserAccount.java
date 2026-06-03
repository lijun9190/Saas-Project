package com.aicode.saas.module.system.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 用户账号模型，表示可登录系统并加入企业空间的自然人账号。
 */
@TableName("sys_user")
public class UserAccount {
    @TableId
    private Long id;
    private String name;
    private String email;
    private String passwordHash;
    private String userType;
    private String roleCode;
    private String status;
    private Long sessionVersion;
    private LocalDateTime credentialsUpdatedAt;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 sys_user 表时由框架填充字段。
     */
    public UserAccount() {
    }

    /**
     * 创建用户账号并保存脱敏后的密码摘要，避免业务层持有明文密码。
     */
    public UserAccount(Long id, String name, String email, String passwordHash) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
        this.userType = "tenant";
        this.roleCode = "member";
        this.status = "active";
        this.sessionVersion = 0L;
        this.credentialsUpdatedAt = LocalDateTime.now();
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getUserType() { return userType; }
    public String getRoleCode() { return roleCode; }
    public String getStatus() { return status; }
    public Long getSessionVersion() { return sessionVersion; }
    public LocalDateTime getCredentialsUpdatedAt() { return credentialsUpdatedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    /**
     * 切换用户账号类型和角色，供平台创建运营账号时显式标记平台身份。
     */
    public void changeIdentity(String userType, String roleCode) {
        this.userType = userType;
        this.roleCode = roleCode;
    }

    /**
     * 变更用户账号启停状态，由平台后台控制账号是否允许继续登录。
     */
    public void changeStatus(String status) {
        this.status = status;
    }

    /**
     * 变更用户角色，供平台后台维护运营账号角色时使用。
     */
    public void changeRole(String roleCode) {
        this.roleCode = roleCode;
    }

    /**
     * 重置用户密码摘要，只接收已加密后的 BCrypt 结果，避免模型层接触明文密码。
     */
    public void resetPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    /**
     * 递增账号会话版本并刷新凭证更新时间，用于让已签发的旧 JWT 主动失效。
     */
    public void bumpSessionVersion() {
        this.sessionVersion = (this.sessionVersion == null ? 0L : this.sessionVersion) + 1L;
        this.credentialsUpdatedAt = LocalDateTime.now();
    }
}
