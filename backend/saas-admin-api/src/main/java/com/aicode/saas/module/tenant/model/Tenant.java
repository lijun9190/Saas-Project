package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 企业租户模型，承载 SaaS 中企业空间与业务数据隔离边界。
 */
@TableName("tenant")
public class Tenant {
    @TableId
    private Long id;
    private String name;
    private String industry;
    private String companySize;
    private String contactName;
    private String contactPhone;
    private String contactEmail;
    private String address;
    private String status;
    private String statusReason;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 tenant 表时由框架填充字段。
     */
    public Tenant() {
    }

    /**
     * 创建企业租户，默认状态为启用，所有业务数据必须归属到该租户。
     */
    public Tenant(Long id, String name) {
        this.id = id;
        this.name = name;
        this.status = "active";
        this.createdAt = LocalDateTime.now();
    }

    /**
     * 更新企业名称，租户资料维护只允许改动当前租户自己的基础展示名称。
     */
    public void changeName(String name) {
        this.name = name;
    }

    /**
     * 更新企业租户启停状态，平台运营停用企业时通过该状态控制后续访问策略。
     */
    public void changeStatus(String status) {
        this.status = status;
    }

    /**
     * 更新企业租户启停状态和结构化原因，平台运营处置企业时必须保留可追溯依据。
     */
    public void changeStatus(String status, String statusReason) {
        this.status = status;
        this.statusReason = statusReason;
    }

    /**
     * 批量更新企业基础资料，便于租户后台维护行业、规模和联系人等真实档案信息。
     */
    public void updateProfile(String name, String industry, String companySize,
                              String contactName, String contactPhone, String contactEmail,
                              String address) {
        this.name = name;
        this.industry = industry;
        this.companySize = companySize;
        this.contactName = contactName;
        this.contactPhone = contactPhone;
        this.contactEmail = contactEmail;
        this.address = address;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getIndustry() { return industry; }
    public String getCompanySize() { return companySize; }
    public String getContactName() { return contactName; }
    public String getContactPhone() { return contactPhone; }
    public String getContactEmail() { return contactEmail; }
    public String getAddress() { return address; }
    public String getStatus() { return status; }
    public String getStatusReason() { return statusReason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
