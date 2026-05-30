package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.TenantLeadFormMapper;
import com.aicode.saas.module.crm.model.TenantLeadForm;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户公开线索表单服务，负责表单 key 生成、列表查询和启停管理。
 */
@Service
public class TenantLeadFormService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final ObjectProvider<TenantLeadFormMapper> tenantLeadFormMapperProvider;

    /**
     * 注入公开表单 Mapper，所有配置都按当前租户边界读写。
     */
    @Autowired
    public TenantLeadFormService(ObjectProvider<TenantLeadFormMapper> tenantLeadFormMapperProvider) {
        this.tenantLeadFormMapperProvider = tenantLeadFormMapperProvider;
    }

    /**
     * 查询当前租户公开表单配置。
     */
    public List<Map<String, Object>> tenantLeadForms(Long tenantId) {
        List<TenantLeadForm> forms = requireMapper().selectList(tenantScope(tenantId).tenantLeadFormQuery()
                .orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (TenantLeadForm form : forms) {
            if (form != null && tenantId.equals(form.getTenantId())) {
                rows.add(formRow(form));
            }
        }
        return rows;
    }

    /**
     * 创建当前租户公开表单 key，默认来源和负责人策略由管理员配置。
     */
    public Map<String, Object> createTenantLeadForm(Long tenantId, Map<String, Object> body) {
        String defaultSource = stringValue(body.get("defaultSource"), "默认来源不能为空");
        String ownerStrategy = ownerStrategy(body.get("ownerStrategy"));
        Long defaultOwnerUserId = optionalLong(body.get("defaultOwnerUserId"));
        TenantLeadForm form = new TenantLeadForm(null, tenantId, generateFormKey(), defaultSource,
                ownerStrategy, defaultOwnerUserId, "active");
        requireMapper().insert(form);
        return formRow(form);
    }

    /**
     * 启用或停用当前租户公开表单。
     */
    public Map<String, Object> updateTenantLeadFormStatus(Long tenantId, Long formId, Map<String, Object> body) {
        String status = status(body.get("status"));
        TenantLeadForm form = requireMapper().selectOne(tenantScope(tenantId).tenantLeadFormQuery().eq("id", formId));
        if (form == null || !tenantId.equals(form.getTenantId())) {
            throw new IllegalArgumentException("公开表单不存在");
        }
        TenantLeadForm updated = new TenantLeadForm(form.getId(), tenantId, form.getFormKey(),
                form.getDefaultSource(), form.getOwnerStrategy(), form.getDefaultOwnerUserId(), status);
        requireMapper().update(updated, tenantScope(tenantId).tenantLeadFormQuery().eq("id", formId));
        return formRow(updated);
    }

    private TenantLeadFormMapper requireMapper() {
        TenantLeadFormMapper mapper = tenantLeadFormMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("公开表单组件不可用");
        }
        return mapper;
    }

    private String generateFormKey() {
        byte[] bytes = new byte[18];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String ownerStrategy(Object value) {
        String strategy = stringValue(value, "负责人策略不能为空");
        if ("load".equals(strategy) || "pool".equals(strategy) || "specified".equals(strategy)) {
            return strategy;
        }
        throw new IllegalArgumentException("负责人策略无效");
    }

    private String status(Object value) {
        String status = stringValue(value, "表单状态不能为空");
        if ("active".equals(status) || "inactive".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("表单状态无效");
    }

    private Long optionalLong(Object value) {
        String text = optionalString(value);
        return text == null ? null : Long.valueOf(text);
    }

    private String stringValue(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private Map<String, Object> formRow(TenantLeadForm form) {
        return row("id", form.getId(), "tenantId", form.getTenantId(), "formKey", form.getFormKey(),
                "defaultSource", form.getDefaultSource(), "ownerStrategy", form.getOwnerStrategy(),
                "defaultOwnerUserId", form.getDefaultOwnerUserId(), "status", form.getStatus(),
                "createdAt", form.getCreatedAt());
    }

    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
