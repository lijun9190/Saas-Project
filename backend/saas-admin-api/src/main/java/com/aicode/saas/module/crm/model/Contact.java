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

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public String getName() { return name; }
    public String getTitle() { return title; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public Boolean getPrimaryContact() { return primaryContact; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
