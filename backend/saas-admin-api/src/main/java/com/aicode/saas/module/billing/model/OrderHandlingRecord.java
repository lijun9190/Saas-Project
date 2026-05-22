package com.aicode.saas.module.billing.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 订单处理历史模型，保存平台运营每次人工处理异常订单的结构化结果。
 */
@TableName("billing_order_handling_record")
public class OrderHandlingRecord {
    @TableId
    private Long id;
    private Long tenantId;
    private String orderNo;
    private String handlingStatus;
    private String handlingNote;
    private Long operatorUserId;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询订单处理历史时由框架填充字段。
     */
    public OrderHandlingRecord() {
    }

    /**
     * 创建订单处理历史，租户、订单号和操作人均来自服务端已校验订单上下文。
     */
    public OrderHandlingRecord(Long id, Long tenantId, String orderNo, String handlingStatus,
                               String handlingNote, Long operatorUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.orderNo = orderNo;
        this.handlingStatus = handlingStatus;
        this.handlingNote = handlingNote;
        this.operatorUserId = operatorUserId;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getOrderNo() { return orderNo; }
    public String getHandlingStatus() { return handlingStatus; }
    public String getHandlingNote() { return handlingNote; }
    public Long getOperatorUserId() { return operatorUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
