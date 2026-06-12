package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.support.PlatformAuditWriter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 平台租户命令服务，负责平台运营对企业租户的启停等写操作。
 */
@Service
public class PlatformTenantCommandService {
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final PlatformTenantQueryService platformTenantQueryService;
    private final PlatformPlanQueryService platformPlanQueryService;
    private final PlatformAuditWriter platformAuditWriter;
    private final ObjectProvider<TenantInitializationTemplateService> initializationTemplateServiceProvider;
    private final List<Map<String, Object>> demoTenants;
    private final AtomicLong tenantIdGenerator;
    private final PlatformTenantDemoDataService demoDataService;
    private RuntimeModeGuard runtimeModeGuard;

    /**
     * 注入租户写操作依赖，状态变更后复用查询服务生成原有平台租户响应结构。
     */
    public PlatformTenantCommandService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                        PlatformTenantQueryService platformTenantQueryService) {
        this(tenantMapperProvider, auditLogMapperProvider, platformTenantQueryService,
                null, new ArrayList<>(), new AtomicLong(2L), null, null);
    }

    /**
     * 注入平台租户写操作依赖，并复用共享演示租户状态，避免创建和列表读取落在两份内存兜底数据上。
     */
    public PlatformTenantCommandService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                        PlatformTenantQueryService platformTenantQueryService,
                                        PlatformPlanQueryService platformPlanQueryService,
                                        PlatformTenantDemoDataService demoDataService) {
        this(tenantMapperProvider, auditLogMapperProvider, platformTenantQueryService, platformPlanQueryService,
                null, null, null, demoDataService);
    }

    /**
     * 注入平台租户写操作依赖和初始化模板服务，供 Spring 在新租户创建后自动应用默认配置。
     */
    @Autowired
    public PlatformTenantCommandService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                        PlatformTenantQueryService platformTenantQueryService,
                                        PlatformPlanQueryService platformPlanQueryService,
                                        PlatformTenantDemoDataService demoDataService,
                                        ObjectProvider<TenantInitializationTemplateService> initializationTemplateServiceProvider) {
        this(tenantMapperProvider, auditLogMapperProvider, platformTenantQueryService, platformPlanQueryService,
                null, null, initializationTemplateServiceProvider, demoDataService);
    }

    /**
     * 注入可复用的套餐查询、演示租户列表和编号生成器，用于旧门面无数据库场景的兼容写入口。
     */
    public PlatformTenantCommandService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                        PlatformTenantQueryService platformTenantQueryService,
                                        PlatformPlanQueryService platformPlanQueryService,
                                        List<Map<String, Object>> demoTenants,
                                        AtomicLong tenantIdGenerator) {
        this(tenantMapperProvider, auditLogMapperProvider, platformTenantQueryService, platformPlanQueryService,
                demoTenants, tenantIdGenerator, null, null);
    }

    /**
     * 注入可选初始化模板服务，测试可通过该构造器验证新租户初始化调用链。
     */
    public PlatformTenantCommandService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                        PlatformTenantQueryService platformTenantQueryService,
                                        PlatformPlanQueryService platformPlanQueryService,
                                        List<Map<String, Object>> demoTenants,
                                        AtomicLong tenantIdGenerator,
                                        ObjectProvider<TenantInitializationTemplateService> initializationTemplateServiceProvider) {
        this(tenantMapperProvider, auditLogMapperProvider, platformTenantQueryService, platformPlanQueryService,
                demoTenants, tenantIdGenerator, initializationTemplateServiceProvider, null);
    }

    /**
     * 初始化平台租户命令依赖，并区分共享演示状态服务与旧版测试兼容状态。
     */
    private PlatformTenantCommandService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                         ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                         PlatformTenantQueryService platformTenantQueryService,
                                         PlatformPlanQueryService platformPlanQueryService,
                                         List<Map<String, Object>> demoTenants,
                                         AtomicLong tenantIdGenerator,
                                         ObjectProvider<TenantInitializationTemplateService> initializationTemplateServiceProvider,
                                         PlatformTenantDemoDataService demoDataService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.platformTenantQueryService = platformTenantQueryService;
        this.platformPlanQueryService = platformPlanQueryService;
        this.platformAuditWriter = new PlatformAuditWriter(auditLogMapperProvider);
        this.initializationTemplateServiceProvider = initializationTemplateServiceProvider;
        this.demoTenants = demoTenants == null ? new ArrayList<>() : demoTenants;
        this.tenantIdGenerator = tenantIdGenerator == null ? new AtomicLong(2L) : tenantIdGenerator;
        this.demoDataService = demoDataService;
    }

    /**
     * 平台启用或停用企业租户，状态和原因由服务端校验后落库，并记录平台操作审计。
     */
    public Map<String, Object> updatePlatformTenantStatus(Long actorUserId, Long tenantId, Map<String, Object> body) {
        String status = normalizePlatformTenantStatus(body.get("status"));
        String statusReason = stringValue(firstPresent(body, "statusReason", "reason"), "状态变更原因不能为空");
        TenantMapper tenantMapper = requireTenantMapper();
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        tenant.changeStatus(status, statusReason);
        tenantMapper.updateById(tenant);
        writePlatformAuditLog(actorUserId, "tenant.status_changed",
                "平台租户 " + tenantId + " 状态更新为 " + status + statusReasonAuditSuffix(statusReason));
        return platformTenantQueryService.platformTenantRow(tenant);
    }

    /**
     * 创建平台演示租户，作为真实租户创建流程完成前的平台运营兜底入口。
     */
    public Map<String, Object> createPlatformTenant(String name, String planCode) {
        if (runtimeModeGuard != null) {
            runtimeModeGuard.requireDemoFallbackAllowed("真实运行模式禁止创建内存演示租户");
        }
        String tenantName = stringValue(name, "租户名称不能为空");
        String normalizedPlanCode = optionalString(planCode) == null ? "free" : optionalString(planCode);
        Map<String, Object> plan = plans().stream()
                .filter(item -> normalizedPlanCode.equals(item.get("code")))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("套餐不存在"));
        if (demoDataService != null) {
            return demoDataService.createTenant(tenantId ->
                    buildDemoTenant(tenantId, tenantName, normalizedPlanCode, plan));
        }
        synchronized (demoTenants) {
            Long tenantId = tenantIdGenerator.incrementAndGet();
            Map<String, Object> tenant = buildDemoTenant(tenantId, tenantName, normalizedPlanCode, plan);
            demoTenants.add(tenant);
            return tenant;
        }
    }

    /**
     * 注入统一运行模式守卫，演示租户创建只能在显式 demo 模式执行。
     */
    @Autowired(required = false)
    public void setRuntimeModeGuard(RuntimeModeGuard runtimeModeGuard) {
        this.runtimeModeGuard = runtimeModeGuard;
    }

    /**
     * 构造并初始化演示租户数据行，编号由外层原子状态边界提供。
     */
    private Map<String, Object> buildDemoTenant(Long tenantId, String tenantName, String planCode,
                                                Map<String, Object> plan) {
        Map<String, Object> tenant = row(
                "tenantId", tenantId,
                "name", tenantName,
                "planCode", planCode,
                "planName", plan.get("name"),
                "status", "active",
                "usage", "0/" + plan.get("customerLimit")
        );
        appendInitializationStatus(tenant);
        return tenant;
    }

    /**
     * 新租户创建后应用默认配置模板，初始化服务缺失时保持旧演示入口行为不变。
     */
    private void appendInitializationStatus(Map<String, Object> tenant) {
        TenantInitializationTemplateService initializationService = initializationTemplateServiceProvider == null
                ? null : initializationTemplateServiceProvider.getIfAvailable();
        if (initializationService == null) {
            return;
        }
        try {
            Map<String, Object> status = initializationService.applyDefaultTemplate((Long) tenant.get("tenantId"),
                    null, "平台新租户创建后自动初始化");
            tenant.put("initializationStatus", status.get("status"));
            tenant.put("initializationCreatedCount", status.get("createdCount"));
            tenant.put("initializationSkippedCount", status.get("skippedCount"));
        } catch (IllegalStateException ex) {
            if (ex.getMessage() == null || !ex.getMessage().contains("组件不可用")) {
                throw ex;
            }
            tenant.put("initializationStatus", "skipped");
            tenant.put("initializationSkippedReason", "初始化组件不可用");
        }
    }

    /**
     * 读取平台套餐列表，优先复用独立套餐查询服务，缺失时保留演示套餐兜底。
     */
    private List<Map<String, Object>> plans() {
        if (platformPlanQueryService != null) {
            return platformPlanQueryService.plans();
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("code", "free", "name", "免费版", "customerLimit", 20));
        rows.add(row("code", "basic", "name", "基础版", "customerLimit", 500));
        rows.add(row("code", "professional", "name", "专业版", "customerLimit", 5000));
        return rows;
    }

    /**
     * 获取租户 Mapper，平台租户状态变更必须真实读取租户主表。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            throw new IllegalStateException("租户查询组件不可用");
        }
        return tenantMapper;
    }

    /**
     * 写入平台侧关键操作审计日志，平台操作不绑定单一租户但必须保留操作者。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        platformAuditWriter.write(actorUserId, action, detail);
    }

    /**
     * 规范化平台租户启停状态，只允许运营写入系统识别的企业状态。
     */
    private String normalizePlatformTenantStatus(Object value) {
        String status = stringValue(value, "租户状态不能为空");
        if ("active".equals(status) || "inactive".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("租户状态只能是 active 或 inactive");
    }

    /**
     * 生成租户状态变更审计中的原因摘要，让审计列表直接展示本次处置依据。
     */
    private String statusReasonAuditSuffix(String statusReason) {
        return "，原因=" + statusReason;
    }

    /**
     * 按字段顺序读取第一个存在的请求值，用于兼容 statusReason 和 reason 两种前端参数名。
     */
    private Object firstPresent(Map<String, Object> body, String... keys) {
        if (body == null || keys == null) {
            return null;
        }
        for (String key : keys) {
            if (body.containsKey(key)) {
                return body.get(key);
            }
        }
        return null;
    }

    /**
     * 读取必填字符串参数，并去除首尾空白。
     */
    private String stringValue(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 读取可选字符串参数，空字符串统一视为未传。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 构造接口返回行，保持旧控制台接口的 Map 响应结构。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
