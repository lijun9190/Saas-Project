package com.aicode.saas.module.billing.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 套餐模型，定义企业可使用的成员数、客户数和功能权益。
 */
@TableName("billing_plan")
public class Plan {
    @TableId
    private String code;
    private String name;
    private int priceCent;
    private int memberLimit;
    private int customerLimit;
    private boolean exportEnabled;
    private boolean analyticsEnabled;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 billing_plan 表时由框架填充字段。
     */
    public Plan() {
    }

    /**
     * 创建套餐权益定义，业务写入前会按这些额度做统一校验。
     */
    public Plan(String code, String name, int priceCent, int memberLimit, int customerLimit,
                boolean exportEnabled, boolean analyticsEnabled) {
        this.code = code;
        this.name = name;
        this.priceCent = priceCent;
        this.memberLimit = memberLimit;
        this.customerLimit = customerLimit;
        this.exportEnabled = exportEnabled;
        this.analyticsEnabled = analyticsEnabled;
    }

    /**
     * 更新套餐运营配置，平台编辑会影响后续订单金额和权益校验，调用前必须完成参数校验。
     */
    public void updateDefinition(String name, int priceCent, int memberLimit, int customerLimit,
                                 boolean exportEnabled, boolean analyticsEnabled) {
        this.name = name;
        this.priceCent = priceCent;
        this.memberLimit = memberLimit;
        this.customerLimit = customerLimit;
        this.exportEnabled = exportEnabled;
        this.analyticsEnabled = analyticsEnabled;
    }

    public String getCode() { return code; }
    public String getName() { return name; }
    public int getPriceCent() { return priceCent; }
    public int getMemberLimit() { return memberLimit; }
    public int getCustomerLimit() { return customerLimit; }
    public boolean isExportEnabled() { return exportEnabled; }
    public boolean isAnalyticsEnabled() { return analyticsEnabled; }
}
