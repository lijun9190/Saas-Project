package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.IndustryTemplateMapper;
import com.aicode.saas.module.crm.model.IndustryTemplate;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户行业模板服务，负责读取预置模板并记录租户套用动作。
 */
@Service
public class TenantIndustryTemplateService {
    private final ObjectProvider<IndustryTemplateMapper> templateMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入行业模板依赖，模板套用只写入站内配置审计。
     */
    @Autowired
    public TenantIndustryTemplateService(ObjectProvider<IndustryTemplateMapper> templateMapperProvider,
                                         ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.templateMapperProvider = templateMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 查询预置行业模板，数据库未初始化时返回内置四类模板。
     */
    public List<Map<String, Object>> templates() {
        List<IndustryTemplate> templates = requireTemplateMapper()
                .selectList(new QueryWrapper<IndustryTemplate>().orderByAsc("id"));
        if (templates == null || templates.isEmpty()) {
            templates = defaultTemplates();
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (IndustryTemplate template : templates) {
            rows.add(templateRow(template));
        }
        return rows;
    }

    /**
     * 套用行业模板，当前实现返回模板配置快照并写入审计，具体配置落地由后续配置服务承接。
     */
    public Map<String, Object> applyTemplate(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String templateCode = requiredString(body.get("templateCode"), "模板编码不能为空");
        IndustryTemplate template = requireTemplateMapper().selectOne(new QueryWrapper<IndustryTemplate>()
                .eq("template_code", templateCode));
        if (template == null) {
            for (IndustryTemplate candidate : defaultTemplates()) {
                if (templateCode.equals(candidate.getTemplateCode())) {
                    template = candidate;
                    break;
                }
            }
        }
        if (template == null) {
            throw new IllegalArgumentException("行业模板不存在");
        }
        writeAudit(tenantId, actorUserId, "industry_template.applied", "套用行业模板 " + template.getTemplateCode());
        Map<String, Object> row = templateRow(template);
        row.put("tenantId", tenantId);
        row.put("applied", true);
        return row;
    }

    private List<IndustryTemplate> defaultTemplates() {
        List<IndustryTemplate> rows = new ArrayList<>();
        rows.add(new IndustryTemplate(1L, "general_sales", "通用销售", "sales",
                "{\"fields\":[\"source\",\"priority\"]}", "{\"objects\":[\"lead\",\"customer\",\"opportunity\"]}",
                "{\"stages\":[\"qualified\",\"proposal\",\"negotiation\",\"won\",\"lost\"]}",
                "{\"rules\":[\"报价后回访\"]}"));
        rows.add(new IndustryTemplate(2L, "b2b_service", "B2B 服务", "service",
                "{\"fields\":[\"industry\",\"companySize\"]}", "{\"objects\":[\"customer\",\"contract\",\"ticket\"]}",
                "{\"stages\":[\"需求确认\",\"方案评估\",\"合同签订\"]}", "{\"rules\":[\"合同到期提醒\"]}"));
        rows.add(new IndustryTemplate(3L, "channel_sales", "渠道销售", "channel",
                "{\"fields\":[\"channelLevel\",\"rebatePolicy\"]}", "{\"objects\":[\"lead\",\"customer\"]}",
                "{\"stages\":[\"渠道报备\",\"联合跟进\",\"成交\"]}", "{\"rules\":[\"渠道客户回访\"]}"));
        rows.add(new IndustryTemplate(4L, "after_sales", "售后服务", "support",
                "{\"fields\":[\"issueType\",\"satisfactionScore\"]}", "{\"objects\":[\"ticket\",\"customer\"]}",
                "{\"stages\":[\"服务受理\",\"处理确认\",\"关闭回访\"]}", "{\"rules\":[\"低满意度提醒\"]}"));
        return rows;
    }

    private Map<String, Object> templateRow(IndustryTemplate template) {
        return row("id", template.getId(), "templateCode", template.getTemplateCode(),
                "templateName", template.getTemplateName(), "templateCategory", template.getTemplateCategory(),
                "fieldConfig", template.getFieldConfig(), "layoutConfig", template.getLayoutConfig(),
                "salesStageConfig", template.getSalesStageConfig(), "automationConfig", template.getAutomationConfig());
    }

    private String requiredString(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private IndustryTemplateMapper requireTemplateMapper() {
        IndustryTemplateMapper mapper = templateMapperProvider == null ? null : templateMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("行业模板组件不可用");
        }
        return mapper;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
