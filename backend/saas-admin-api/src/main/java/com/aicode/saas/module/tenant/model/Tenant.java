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
    private String status;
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

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
