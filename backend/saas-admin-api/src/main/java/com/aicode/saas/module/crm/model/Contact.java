package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 联系人模型，表示当前租户某个客户下可独立维护的业务联系人。
 */
@TableName("crm_contact")
public class Contact {
    @TableId
    private Long id;
    private Long tenantId;
    private Long customerId;
    private String name;
    private String title;
    private String phone;
    private String email;
    @TableField("is_primary")
    private Boolean primaryContact;
    private String decisionRole;
    private String decisionRelation;
    private String influenceLevel;
    @TableField("is_key_contact")
    private Boolean keyContact;
    private String department;
    private String remark;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 crm_contact 表时由框架填充字段。
     */
    public Contact() {
    }

    /**
     * 创建客户联系人，租户和客户编号必须来自服务端已校验的当前租户上下文。
     */
    public Contact(Long id, Long tenantId, Long customerId, String name, String title,
                   String phone, String email, Boolean primaryContact) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.name = name;
        this.title = title;
        this.phone = phone;
        this.email = email;
        this.primaryContact = Boolean.TRUE.equals(primaryContact);
        this.createdAt = LocalDateTime.now();
    }

    /**
     * 更新联系人基础资料，保留租户和客户归属，避免编辑动作改变多租户数据边界。
     */
    public void updateBasicInfo(String name, String title, String phone, String email, Boolean primaryContact) {
        this.name = name;
        this.title = title;
        this.phone = phone;
        this.email = email;
        this.primaryContact = Boolean.TRUE.equals(primaryContact);
    }

    /**
     * 更新联系人决策链信息，用于客户 360 识别决策人、影响人和关键联系人。
     */
    public void updateDecisionInfo(String decisionRole, String decisionRelation, String influenceLevel,
                                   Boolean keyContact, String department, String remark) {
        this.decisionRole = decisionRole;
        this.decisionRelation = decisionRelation;
        this.influenceLevel = influenceLevel;
        this.keyContact = Boolean.TRUE.equals(keyContact);
        this.department = department;
        this.remark = remark;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public String getName() { return name; }
    public String getTitle() { return title; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public Boolean getPrimaryContact() { return primaryContact; }
    public String getDecisionRole() { return decisionRole; }
    public String getDecisionRelation() { return decisionRelation; }
    public String getInfluenceLevel() { return influenceLevel; }
    public Boolean getKeyContact() { return keyContact; }
    public String getDepartment() { return department; }
    public String getRemark() { return remark; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
