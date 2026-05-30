package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户销售管道模型，保存企业自定义销售流程的管道入口。
 */
@TableName("crm_sales_pipeline")
public class SalesPipeline {
    @TableId
    private Long id;
    private Long tenantId;
    private String pipelineCode;
    private String pipelineName;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public SalesPipeline() {
    }

    /**
     * 创建租户销售管道，租户编号必须来自服务端可信上下文。
     */
    public SalesPipeline(Long id, Long tenantId, String pipelineCode, String pipelineName, String status) {
        this.id = id;
        this.tenantId = tenantId;
        this.pipelineCode = pipelineCode;
        this.pipelineName = pipelineName;
        this.status = status;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getPipelineCode() { return pipelineCode; }
    public String getPipelineName() { return pipelineName; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
