package com.aicode.saas.module.auth.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 登录日志模型，用结构化字段记录登录结果、来源和失败原因，便于平台安全审计。
 */
@TableName("auth_login_log")
public class LoginLog {
    @TableId
    private Long id;
    private Long tenantId;
    private Long actorUserId;
    private String loginAccount;
    private String userType;
    private String loginResult;
    private String failureReason;
    private String ipAddress;
    private String userAgent;
    private String deviceFingerprint;
    private String loginRegion;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 auth_login_log 表时由框架填充字段。
     */
    public LoginLog() {
    }

    /**
     * 创建登录日志，账号字段只保存脱敏值，避免把未知账号原文写入日志表。
     */
    public LoginLog(Long tenantId, Long actorUserId, String loginAccount, String userType,
                    String loginResult, String failureReason, String ipAddress, String userAgent) {
        this(tenantId, actorUserId, loginAccount, userType, loginResult, failureReason, ipAddress, userAgent, null);
    }

    /**
     * 创建登录日志并保存设备短指纹，指纹由服务端不可逆摘要生成，不保存原始组合明文。
     */
    public LoginLog(Long tenantId, Long actorUserId, String loginAccount, String userType,
                    String loginResult, String failureReason, String ipAddress, String userAgent,
                    String deviceFingerprint) {
        this(tenantId, actorUserId, loginAccount, userType, loginResult, failureReason, ipAddress, userAgent,
                deviceFingerprint, null);
    }

    /**
     * 创建登录日志并保存粗粒度登录地区，地区只按 IP 归类，不保存精确地理位置。
     */
    public LoginLog(Long tenantId, Long actorUserId, String loginAccount, String userType,
                    String loginResult, String failureReason, String ipAddress, String userAgent,
                    String deviceFingerprint, String loginRegion) {
        this.tenantId = tenantId;
        this.actorUserId = actorUserId;
        this.loginAccount = loginAccount;
        this.userType = userType;
        this.loginResult = loginResult;
        this.failureReason = failureReason;
        this.ipAddress = ipAddress;
        this.userAgent = userAgent;
        this.deviceFingerprint = deviceFingerprint;
        this.loginRegion = loginRegion;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getActorUserId() { return actorUserId; }
    public String getLoginAccount() { return loginAccount; }
    public String getUserType() { return userType; }
    public String getLoginResult() { return loginResult; }
    public String getFailureReason() { return failureReason; }
    public String getIpAddress() { return ipAddress; }
    public String getUserAgent() { return userAgent; }
    public String getDeviceFingerprint() { return deviceFingerprint; }
    public String getLoginRegion() { return loginRegion; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
