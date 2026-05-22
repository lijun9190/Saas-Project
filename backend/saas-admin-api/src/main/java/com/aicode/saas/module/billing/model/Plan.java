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
    private int leadLimit;
    private boolean exportEnabled;
    private boolean analyticsEnabled;
    private int monthlyExportLimit;
    private int automationRuleLimit;
    private String reportLevel;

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
        this(code, name, priceCent, memberLimit, customerLimit, defaultLeadLimit(code),
                exportEnabled, analyticsEnabled, defaultMonthlyExportLimit(code),
                defaultAutomationRuleLimit(code), defaultReportLevel(code));
    }

    /**
     * 创建完整套餐权益定义，包含容量、导出次数、自动化规则和报表访问等级。
     */
    public Plan(String code, String name, int priceCent, int memberLimit, int customerLimit, int leadLimit,
                boolean exportEnabled, boolean analyticsEnabled, int monthlyExportLimit,
                int automationRuleLimit, String reportLevel) {
        this.code = code;
        this.name = name;
        this.priceCent = priceCent;
        this.memberLimit = memberLimit;
        this.customerLimit = customerLimit;
        this.leadLimit = leadLimit;
        this.exportEnabled = exportEnabled;
        this.analyticsEnabled = analyticsEnabled;
        this.monthlyExportLimit = monthlyExportLimit;
        this.automationRuleLimit = automationRuleLimit;
        this.reportLevel = reportLevel;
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
        this.leadLimit = defaultLeadLimit(code);
        this.exportEnabled = exportEnabled;
        this.analyticsEnabled = analyticsEnabled;
        this.monthlyExportLimit = defaultMonthlyExportLimit(code);
        this.automationRuleLimit = defaultAutomationRuleLimit(code);
        this.reportLevel = defaultReportLevel(code);
    }

    public String getCode() { return code; }
    public String getName() { return name; }
    public int getPriceCent() { return priceCent; }
    public int getMemberLimit() { return memberLimit; }
    public int getCustomerLimit() { return customerLimit; }
    public int getLeadLimit() { return leadLimit; }
    public boolean isExportEnabled() { return exportEnabled; }
    public boolean isAnalyticsEnabled() { return analyticsEnabled; }
    public int getMonthlyExportLimit() { return monthlyExportLimit; }
    public int getAutomationRuleLimit() { return automationRuleLimit; }
    public String getReportLevel() { return reportLevel; }

    /**
     * 为旧测试和历史内存兜底套餐补齐线索容量，避免旧构造入口产生不可用权益。
     */
    private static int defaultLeadLimit(String code) {
        if ("professional".equals(code)) {
            return 20000;
        }
        if ("basic".equals(code)) {
            return 2000;
        }
        return 50;
    }

    /**
     * 为旧套餐构造入口补齐月导出次数，保持与 5.2 定义口径一致。
     */
    private static int defaultMonthlyExportLimit(String code) {
        if ("professional".equals(code)) {
            return 200;
        }
        if ("basic".equals(code)) {
            return 20;
        }
        return 0;
    }

    /**
     * 为旧套餐构造入口补齐可配置自动化规则数量。
     */
    private static int defaultAutomationRuleLimit(String code) {
        if ("professional".equals(code)) {
            return 20;
        }
        if ("basic".equals(code)) {
            return 3;
        }
        return 0;
    }

    /**
     * 为旧套餐构造入口补齐报表访问等级，后续报表拦截统一读取该字段。
     */
    private static String defaultReportLevel(String code) {
        if ("professional".equals(code)) {
            return "advanced";
        }
        if ("basic".equals(code)) {
            return "basic";
        }
        return "none";
    }
}
