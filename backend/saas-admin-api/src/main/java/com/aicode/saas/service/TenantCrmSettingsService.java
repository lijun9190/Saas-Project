package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.TenantCrmSettingMapper;
import com.aicode.saas.module.crm.model.TenantCrmSetting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 租户 CRM 设置服务，负责提醒阈值、销售目标和客户评分权重的读取、校验、保存与审计。
 */
@Service
public class TenantCrmSettingsService {
    private static final Logger log = LoggerFactory.getLogger(TenantCrmSettingsService.class);
    private static final int DEFAULT_STALE_CUSTOMER_DAYS = 30;
    private static final int DEFAULT_DUE_SOON_TASK_HOURS = 24;
    private static final int DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS = 7;
    private static final int DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT = 65;
    private static final int DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT = 20;
    private static final int DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT = 35;

    private final ObjectProvider<TenantCrmSettingMapper> tenantCrmSettingMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private TenantCrmSettingMapper tenantCrmSettingMapper;
    private RuntimeModeGuard runtimeModeGuard;

    /**
     * 注入 CRM 设置 Mapper 和审计 Mapper，所有设置读写都必须绑定服务端可信租户编号。
     */
    @Autowired
    public TenantCrmSettingsService(ObjectProvider<TenantCrmSettingMapper> tenantCrmSettingMapperProvider,
                                    ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.tenantCrmSettingMapperProvider = tenantCrmSettingMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 提供旧控制台门面手动构造入口，兼容门面中按字段注入的可选 CRM 设置 Mapper。
     */
    public TenantCrmSettingsService(TenantCrmSettingMapper tenantCrmSettingMapper,
                                    ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this((ObjectProvider<TenantCrmSettingMapper>) null, auditLogMapperProvider);
        this.tenantCrmSettingMapper = tenantCrmSettingMapper;
    }

    /**
     * 查询当前租户 CRM 设置，缺少配置表或配置行时返回兼容默认值，避免影响已有企业使用。
     */
    public Map<String, Object> tenantCrmSettings(Long tenantId) {
        return tenantCrmSettingRow(loadTenantCrmSetting(tenantId));
    }

    /**
     * 更新当前租户 CRM 设置，租户编号来自登录态，阈值和目标金额统一由服务端校验。
     */
    public Map<String, Object> updateTenantCrmSettings(Long tenantId, Long actorUserId, Map<String, Object> body) {
        TenantCrmSettingMapper mapper = requireTenantCrmSettingMapper();
        TenantCrmSetting setting = mapper.selectOne(tenantScope(tenantId).tenantCrmSettingQuery());
        int staleCustomerDays = normalizeStaleCustomerDays(body.get("staleCustomerDays"));
        Long monthlySalesGoalCent = normalizeMonthlySalesGoalCent(body.get("monthlySalesGoalCent"));
        int dueSoonTaskHours = normalizeDueSoonTaskHours(body.get("dueSoonTaskHours"));
        int opportunityCloseReminderDays = normalizeOpportunityCloseReminderDays(
                body.get("opportunityCloseReminderDays"));
        int customerPriorityScoreWeight = normalizeCustomerScoreWeight(
                body.get("customerPriorityScoreWeight"), DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT,
                "客户优先级评分权重");
        int customerUnfollowedScoreWeight = normalizeCustomerScoreWeight(
                body.get("customerUnfollowedScoreWeight"), DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT,
                "客户未跟进评分权重");
        int customerOpportunityScoreWeight = normalizeCustomerScoreWeight(
                body.get("customerOpportunityScoreWeight"), DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT,
                "客户商机金额评分权重");
        if (setting == null) {
            setting = new TenantCrmSetting(null, tenantId, staleCustomerDays, monthlySalesGoalCent,
                    dueSoonTaskHours, opportunityCloseReminderDays, customerPriorityScoreWeight,
                    customerUnfollowedScoreWeight, customerOpportunityScoreWeight, actorUserId);
            mapper.insert(setting);
        } else {
            setting.updateSettings(staleCustomerDays, monthlySalesGoalCent, dueSoonTaskHours,
                    opportunityCloseReminderDays, customerPriorityScoreWeight, customerUnfollowedScoreWeight,
                    customerOpportunityScoreWeight, actorUserId);
            mapper.updateById(setting);
        }
        writeTenantAuditLog(tenantId, actorUserId, "crm_setting.updated",
                "更新CRM设置，长期未跟进阈值=" + staleCustomerDays + "天，临近任务提醒="
                        + dueSoonTaskHours + "小时，预计成交提醒=" + opportunityCloseReminderDays
                        + "天，客户评分权重=" + customerPriorityScoreWeight + "/"
                        + customerUnfollowedScoreWeight + "/" + customerOpportunityScoreWeight
                        + "，月销售目标=" + monthlySalesGoalCent);
        return tenantCrmSettingRow(setting);
    }

    /**
     * 获取租户 CRM 设置 Mapper，提醒规则和销售目标必须真实落库后才能被工作台复用。
     */
    private TenantCrmSettingMapper requireTenantCrmSettingMapper() {
        TenantCrmSettingMapper mapper = tenantCrmSettingMapper();
        if (mapper == null) {
            throw new IllegalStateException("CRM设置组件不可用");
        }
        return mapper;
    }

    /**
     * 获取可选租户 CRM 设置 Mapper，读取配置时允许缺失并回落默认设置。
     */
    private TenantCrmSettingMapper tenantCrmSettingMapper() {
        if (tenantCrmSettingMapper != null) {
            return tenantCrmSettingMapper;
        }
        return tenantCrmSettingMapperProvider == null ? null : tenantCrmSettingMapperProvider.getIfAvailable();
    }

    /**
     * 读取租户 CRM 设置，数据库不可用时返回内存默认对象，避免工作台因配置表缺失中断。
     */
    private TenantCrmSetting loadTenantCrmSetting(Long tenantId) {
        TenantCrmSettingMapper mapper = tenantCrmSettingMapper();
        if (runtimeModeGuard != null) {
            runtimeModeGuard.requireDependency(mapper, "CRM设置数据源不可用");
        }
        if (mapper == null) {
            return defaultTenantCrmSetting(tenantId);
        }
        try {
            TenantCrmSetting setting = mapper.selectOne(tenantScope(tenantId).tenantCrmSettingQuery());
            return setting == null ? defaultTenantCrmSetting(tenantId) : setting;
        } catch (RuntimeException ex) {
            // 真实模式必须暴露稳定故障语义，演示和测试模式才允许使用默认阈值。
            log.warn("租户CRM设置读取失败: tenantId={}, errorType={}",
                    tenantId, ex.getClass().getSimpleName());
            if (runtimeModeGuard != null && runtimeModeGuard.isRealMode()) {
                throw new com.aicode.saas.common.RuntimeDependencyUnavailableException("CRM设置读取失败，请稍后重试");
            }
            return defaultTenantCrmSetting(tenantId);
        }
    }

    /**
     * 注入统一运行模式守卫，真实模式禁止配置组件缺失或查询异常时回落默认值。
     */
    @Autowired(required = false)
    public void setRuntimeModeGuard(RuntimeModeGuard runtimeModeGuard) {
        this.runtimeModeGuard = runtimeModeGuard;
    }

    /**
     * 构造租户 CRM 设置默认值，长期未跟进阈值保持历史 30 天，销售目标默认为未配置。
     */
    private TenantCrmSetting defaultTenantCrmSetting(Long tenantId) {
        return new TenantCrmSetting(null, tenantId, DEFAULT_STALE_CUSTOMER_DAYS, 0L,
                DEFAULT_DUE_SOON_TASK_HOURS, DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS,
                DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT, DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT,
                DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT, null);
    }

    /**
     * 将 CRM 设置转换为接口字段，前端只展示规则值和更新时间，不暴露内部 SQL 或环境信息。
     */
    private Map<String, Object> tenantCrmSettingRow(TenantCrmSetting setting) {
        return row(
                "tenantId", setting.getTenantId(),
                "staleCustomerDays", setting.getStaleCustomerDays(),
                "monthlySalesGoalCent", setting.getMonthlySalesGoalCent(),
                "dueSoonTaskHours", safeDueSoonTaskHours(setting),
                "opportunityCloseReminderDays", safeOpportunityCloseReminderDays(setting),
                "customerPriorityScoreWeight", safeCustomerPriorityScoreWeight(setting),
                "customerUnfollowedScoreWeight", safeCustomerUnfollowedScoreWeight(setting),
                "customerOpportunityScoreWeight", safeCustomerOpportunityScoreWeight(setting),
                "updatedBy", setting.getUpdatedBy(),
                "updatedAt", setting.getUpdatedAt()
        );
    }

    /**
     * 读取临近任务提醒小时数，兼容历史配置行缺少新字段的情况。
     */
    private int safeDueSoonTaskHours(TenantCrmSetting setting) {
        return setting.getDueSoonTaskHours() == null
                ? DEFAULT_DUE_SOON_TASK_HOURS
                : setting.getDueSoonTaskHours();
    }

    /**
     * 读取预计成交临近提醒天数，兼容历史配置行缺少新字段的情况。
     */
    private int safeOpportunityCloseReminderDays(TenantCrmSetting setting) {
        return setting.getOpportunityCloseReminderDays() == null
                ? DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS
                : setting.getOpportunityCloseReminderDays();
    }

    /**
     * 读取客户优先级评分权重，兼容历史配置行缺少新字段的情况。
     */
    private int safeCustomerPriorityScoreWeight(TenantCrmSetting setting) {
        return setting.getCustomerPriorityScoreWeight() == null
                ? DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT
                : setting.getCustomerPriorityScoreWeight();
    }

    /**
     * 读取客户未跟进评分权重，兼容历史配置行缺少新字段的情况。
     */
    private int safeCustomerUnfollowedScoreWeight(TenantCrmSetting setting) {
        return setting.getCustomerUnfollowedScoreWeight() == null
                ? DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT
                : setting.getCustomerUnfollowedScoreWeight();
    }

    /**
     * 读取客户商机金额评分权重，兼容历史配置行缺少新字段的情况。
     */
    private int safeCustomerOpportunityScoreWeight(TenantCrmSetting setting) {
        return setting.getCustomerOpportunityScoreWeight() == null
                ? DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT
                : setting.getCustomerOpportunityScoreWeight();
    }

    /**
     * 规范化长期未跟进阈值，限制在 7 到 180 天，防止过小或过大配置让提醒失真。
     */
    private int normalizeStaleCustomerDays(Object value) {
        Integer days = optionalIntValue(value, DEFAULT_STALE_CUSTOMER_DAYS);
        if (days < 7 || days > 180) {
            throw new IllegalArgumentException("长期未跟进阈值必须在 7 到 180 天之间");
        }
        return days;
    }

    /**
     * 规范化任务临近截止提醒小时数，避免配置过小或过大导致待办优先级失真。
     */
    private int normalizeDueSoonTaskHours(Object value) {
        Integer hours = optionalIntValue(value, DEFAULT_DUE_SOON_TASK_HOURS);
        if (hours < 1 || hours > 168) {
            throw new IllegalArgumentException("临近任务提醒小时数必须在 1 到 168 之间");
        }
        return hours;
    }

    /**
     * 规范化预计成交临近提醒天数，先作为租户级配置沉淀，后续商机提醒统一复用。
     */
    private int normalizeOpportunityCloseReminderDays(Object value) {
        Integer days = optionalIntValue(value, DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS);
        if (days < 1 || days > 60) {
            throw new IllegalArgumentException("预计成交提醒天数必须在 1 到 60 之间");
        }
        return days;
    }

    /**
     * 规范化客户评分权重，单项允许为 0，但三项上限由服务端控制，避免评分被异常配置放大。
     */
    private int normalizeCustomerScoreWeight(Object value, int defaultValue, String fieldName) {
        Integer weight = optionalIntValue(value, defaultValue);
        if (weight < 0 || weight > 100) {
            throw new IllegalArgumentException(fieldName + "必须在 0 到 100 之间");
        }
        return weight;
    }

    /**
     * 规范化月度销售目标金额，0 表示暂不启用目标达成率。
     */
    private Long normalizeMonthlySalesGoalCent(Object value) {
        Long amount = optionalLongValue(value, 0L);
        if (amount < 0) {
            throw new IllegalArgumentException("月度销售目标不能小于 0");
        }
        return amount;
    }

    /**
     * 写入租户侧关键动作审计日志，Mapper 缺失时保持静默兼容无数据库测试场景。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 创建当前租户的查询工厂，CRM 读写入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 读取可选整数参数，未传值时使用服务端默认值，避免旧前端必须立即补齐新配置字段。
     */
    private Integer optionalIntValue(Object value, Integer defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        return intValue(value, "数字格式无效");
    }

    /**
     * 读取整数参数，兼容 JSON 数字和字符串数字，错误时返回清晰业务提示。
     */
    private int intValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取可选数字参数，未传值时使用服务端默认编号，避免前端必须传入当前操作者编号。
     */
    private Long optionalLongValue(Object value, Long defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        return longValue(value, "编号格式无效");
    }

    /**
     * 读取长整型参数，兼容 JSON 数字和字符串数字，错误时返回稳定业务提示。
     */
    private Long longValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 组装接口返回行，保持旧门面的 Map 响应结构不变。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
