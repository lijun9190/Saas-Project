package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.TenantLeadFormMapper;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.TenantLeadForm;
import com.aicode.saas.security.RateLimitExceededException;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 公开线索提交服务，负责公开表单 key 校验、来源限流和线索落库。
 */
@Service
public class PublicLeadCaptureService {
    private static final String FORM_BOOTSTRAP_BYPASS_REASON = "public-lead-form-key-bootstrap";
    private static final int MAX_SUBMISSIONS_PER_WINDOW = 5;
    private static final long RATE_LIMIT_WINDOW_SECONDS = 300L;
    private static final int MAX_RATE_WINDOW_ENTRIES = 10000;

    private final ObjectProvider<TenantLeadFormMapper> tenantLeadFormMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final TenantSqlScopeExecutor tenantSqlScopeExecutor;
    private final ExternalTenantStatusGuard externalTenantStatusGuard;
    private final Map<String, RateWindow> rateWindows = new ConcurrentHashMap<>();

    /**
     * 注入公开表单配置和线索 Mapper，公开入口只能通过表单 key 推导租户。
     */
    public PublicLeadCaptureService(ObjectProvider<TenantLeadFormMapper> tenantLeadFormMapperProvider,
                                    ObjectProvider<LeadMapper> leadMapperProvider) {
        this(tenantLeadFormMapperProvider, leadMapperProvider, new TenantSqlScopeExecutor(),
                ExternalTenantStatusGuard.testBypass());
    }

    /**
     * 注入公开表单、线索 Mapper 和租户 SQL 执行器，租户只能从已验证表单推导。
     */
    @Autowired
    public PublicLeadCaptureService(ObjectProvider<TenantLeadFormMapper> tenantLeadFormMapperProvider,
                                    ObjectProvider<LeadMapper> leadMapperProvider,
                                    TenantSqlScopeExecutor tenantSqlScopeExecutor,
                                    ExternalTenantStatusGuard externalTenantStatusGuard) {
        this.tenantLeadFormMapperProvider = tenantLeadFormMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.tenantSqlScopeExecutor = tenantSqlScopeExecutor == null
                ? new TenantSqlScopeExecutor() : tenantSqlScopeExecutor;
        this.externalTenantStatusGuard = externalTenantStatusGuard;
    }

    /**
     * 提交公开线索，表单 key 决定租户和默认来源，客户端 IP 只用于限流不写入业务表。
     */
    public Map<String, Object> submitPublicLead(String formKey, String clientIp, Map<String, Object> body) {
        try {
            TenantLeadForm form = loadActiveForm(formKey);
            requireExternalTenantActive(form.getTenantId());
            checkRateLimit(form.getFormKey(), clientIp);
            String name = stringValue(body.get("name"), "线索名称不能为空");
            String source = optionalString(body.get("source"));
            if (source == null) {
                source = optionalString(form.getDefaultSource());
            }
            if (source == null) {
                source = "公开表单";
            }
            Lead lead = new Lead(null, form.getTenantId(), name, source, null);
            lead.updateContactInfo(normalizeLeadPhone(body.get("phone")), normalizeLeadEmail(body.get("email")));
            lead.updateAttribution(optionalString(body.get("channel")), optionalString(body.get("campaign")),
                    optionalString(body.get("utmSource")), optionalString(body.get("utmMedium")),
                    optionalString(body.get("utmCampaign")), optionalString(body.get("utmContent")),
                    optionalString(body.get("utmTerm")));
            tenantSqlScopeExecutor.withTenant(form.getTenantId(), () -> requireLeadMapper().insert(lead));
            return row("tenantId", form.getTenantId(), "name", lead.getName(), "source", lead.getSource());
        } catch (RuntimeException exception) {
            throw safePublicException(exception);
        }
    }

    /**
     * 隐藏底层 SQL、JDBC 和内部类路径，仅向匿名调用方返回稳定的业务错误。
     */
    private RuntimeException safePublicException(RuntimeException exception) {
        String message = exception == null ? null : exception.getMessage();
        if (containsInternalDiagnostics(message)) {
            return new IllegalStateException("公开线索提交失败");
        }
        return exception;
    }

    /**
     * 判断异常消息是否包含不应暴露给匿名调用方的底层诊断信息。
     */
    private boolean containsInternalDiagnostics(String message) {
        return message == null
                || message.matches("(?is).*(select|insert|update|delete)\\s+.*")
                || message.matches("(?is).*(jdbc:|java\\.|org\\.|com\\.aicode\\.|[/\\\\].*\\.java).*");
    }

    /**
     * 在限流和业务写入前校验表单所属企业状态，停用企业不能继续占用配额或新增线索。
     */
    private void requireExternalTenantActive(Long tenantId) {
        if (externalTenantStatusGuard == null) {
            throw new IllegalStateException("企业状态组件不可用");
        }
        externalTenantStatusGuard.requireActive(tenantId);
    }

    /**
     * 根据公开 key 读取启用中的表单配置，避免未知 key 写入任意租户。
     */
    private TenantLeadForm loadActiveForm(String formKey) {
        String key = stringValue(formKey, "公开表单不可用");
        TenantLeadFormMapper mapper = tenantLeadFormMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("公开表单组件不可用");
        }
        // 匿名请求只允许按服务端固定条件精确定位表单，取得租户后立即退出绕过作用域。
        TenantLeadForm form = tenantSqlScopeExecutor.withBypass(FORM_BOOTSTRAP_BYPASS_REASON,
                () -> mapper.selectOne(new QueryWrapper<TenantLeadForm>()
                        .eq("form_key", key)
                        .eq("status", "active")));
        if (form == null || !"active".equals(form.getStatus())) {
            throw new IllegalArgumentException("公开表单不可用");
        }
        return form;
    }

    /**
     * 对同一表单和来源地址做内存限流，避免公开入口短时间刷入垃圾线索。
     */
    private void checkRateLimit(String formKey, String clientIp) {
        String key = formKey + ":" + optionalString(clientIp);
        LocalDateTime now = LocalDateTime.now();
        cleanupExpiredRateWindows(now);
        ensureRateWindowCapacity(key);
        RateWindow window = rateWindows.compute(key, (ignored, oldWindow) -> {
            if (oldWindow == null || oldWindow.startedAt.plusSeconds(RATE_LIMIT_WINDOW_SECONDS).isBefore(now)) {
                return new RateWindow(now, 1);
            }
            oldWindow.count++;
            return oldWindow;
        });
        if (window.count > MAX_SUBMISSIONS_PER_WINDOW) {
            throw new RateLimitExceededException("公开线索提交过于频繁");
        }
    }

    /**
     * 清理已经过期的限流窗口，避免大量一次性来源长期占用进程内存。
     */
    private void cleanupExpiredRateWindows(LocalDateTime now) {
        rateWindows.entrySet().removeIf(entry -> isRateWindowExpired(entry.getValue(), now));
    }

    /**
     * 新增来源前检查窗口总量，超过上限时拒绝新来源但允许已有来源继续按频率限流。
     */
    private void ensureRateWindowCapacity(String key) {
        if (!rateWindows.containsKey(key) && rateWindows.size() >= MAX_RATE_WINDOW_ENTRIES) {
            throw new RateLimitExceededException("公开线索来源过多，请稍后再试");
        }
    }

    /**
     * 判断限流窗口是否已经过期，过期标准与重新计数逻辑保持一致。
     */
    private boolean isRateWindowExpired(RateWindow window, LocalDateTime now) {
        return window.startedAt.plusSeconds(RATE_LIMIT_WINDOW_SECONDS).isBefore(now);
    }

    /**
     * 获取线索 Mapper，公开提交必须真实落库。
     */
    private LeadMapper requireLeadMapper() {
        LeadMapper mapper = leadMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("线索组件不可用");
        }
        return mapper;
    }

    /**
     * 规范化公开提交手机号，只保留稳定可比较格式。
     */
    private String normalizeLeadPhone(Object value) {
        String phone = optionalString(value);
        if (phone == null) {
            return null;
        }
        String normalized = phone.replaceAll("[\\s\\-()]", "");
        if (!normalized.matches("^\\+?\\d{6,20}$")) {
            throw new IllegalArgumentException("线索电话格式不正确");
        }
        return normalized;
    }

    /**
     * 规范化公开提交邮箱，避免大小写造成重复线索。
     */
    private String normalizeLeadEmail(Object value) {
        String email = optionalString(value);
        if (email == null) {
            return null;
        }
        String normalized = email.toLowerCase();
        if (!normalized.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            throw new IllegalArgumentException("线索邮箱格式不正确");
        }
        return normalized;
    }

    /**
     * 读取必填文本并去除首尾空白。
     */
    private String stringValue(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 读取可选文本，空白值按未提交处理。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 组装接口响应行，避免公开接口暴露内部表单配置。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 公开提交限流窗口，按表单 key 和来源地址独立计数。
     */
    private static class RateWindow {
        private final LocalDateTime startedAt;
        private int count;

        private RateWindow(LocalDateTime startedAt, int count) {
            this.startedAt = startedAt;
            this.count = count;
        }
    }
}
