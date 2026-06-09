package com.aicode.saas.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 租户导入模板服务，集中提供受控导入对象、字段白名单和租户配置后的模板元数据。
 */
@Service
public class TenantImportTemplateService {
    private static final List<String> OBJECT_ORDER = Arrays.asList(
            "customer", "contact", "lead", "opportunity", "contract", "ticket", "visit", "follow_record");

    private final ObjectProvider<TenantDictionaryConfigService> dictionaryConfigServiceProvider;
    private final ObjectProvider<TenantStageConfigService> stageConfigServiceProvider;
    private final ObjectProvider<TenantFieldConfigService> fieldConfigServiceProvider;
    private final ObjectProvider<TenantFieldRuleService> fieldRuleServiceProvider;
    private final Map<String, ImportObjectDefinition> definitions = new LinkedHashMap<>();

    /**
     * 注入租户业务配置服务，模板字段按内置白名单输出，并可叠加租户字典、阶段、显示和必填规则。
     */
    @Autowired
    public TenantImportTemplateService(ObjectProvider<TenantDictionaryConfigService> dictionaryConfigServiceProvider,
                                       ObjectProvider<TenantStageConfigService> stageConfigServiceProvider,
                                       ObjectProvider<TenantFieldConfigService> fieldConfigServiceProvider,
                                       ObjectProvider<TenantFieldRuleService> fieldRuleServiceProvider) {
        this.dictionaryConfigServiceProvider = dictionaryConfigServiceProvider;
        this.stageConfigServiceProvider = stageConfigServiceProvider;
        this.fieldConfigServiceProvider = fieldConfigServiceProvider;
        this.fieldRuleServiceProvider = fieldRuleServiceProvider;
        registerDefinitions();
    }

    /**
     * 查询全部受控导入模板，返回顺序与跨对象导入依赖顺序一致。
     */
    public List<Map<String, Object>> templates(Long tenantId) {
        requirePositive(tenantId, "租户ID不能为空");
        List<Map<String, Object>> rows = new ArrayList<>();
        for (String objectType : OBJECT_ORDER) {
            rows.add(template(tenantId, objectType));
        }
        return rows;
    }

    /**
     * 查询单个导入模板，字段只来自后端白名单并按租户配置补充展示名、字典和阶段选项。
     */
    public Map<String, Object> template(Long tenantId, String objectType) {
        requirePositive(tenantId, "租户ID不能为空");
        ImportObjectDefinition definition = definition(objectType);
        Map<String, Map<String, Object>> displayOverrides = fieldDisplayOverrides(tenantId, definition.objectType);
        Set<String> requiredOverrides = requiredRuleFields(tenantId, definition.objectType);
        List<Map<String, Object>> fields = new ArrayList<>();
        for (ImportFieldDefinition field : definition.fields) {
            Map<String, Object> row = fieldRow(field, displayOverrides.get(field.fieldCode),
                    requiredOverrides.contains(field.fieldCode), tenantId);
            fields.add(row);
        }
        return row("objectType", definition.objectType, "objectName", definition.objectName,
                "description", definition.description, "fields", fields);
    }

    /**
     * 校验前端字段映射，目标字段必须命中当前对象模板白名单，输出稳定字段编码供预检服务复用。
     */
    public Map<String, Object> validateFieldMapping(Long tenantId, String objectType, Map<String, Object> fieldMapping) {
        requirePositive(tenantId, "租户ID不能为空");
        ImportObjectDefinition definition = definition(objectType);
        if (fieldMapping == null || fieldMapping.isEmpty()) {
            throw new IllegalArgumentException("字段映射不能为空");
        }
        Set<String> allowedFields = new LinkedHashSet<>();
        for (ImportFieldDefinition field : definition.fields) {
            allowedFields.add(field.fieldCode);
        }
        Map<String, String> normalizedMapping = new LinkedHashMap<>();
        List<String> targetFields = new ArrayList<>();
        for (Map.Entry<String, Object> entry : fieldMapping.entrySet()) {
            String sourceHeader = requiredString(entry.getKey(), "源字段不能为空");
            String targetField = requiredString(entry.getValue(), "目标字段不能为空");
            if (allowedFields.contains(sourceHeader) && allowedFields.contains(targetField)) {
                throw new IllegalArgumentException("字段映射方向存在歧义，请使用 CSV 表头到目标字段的映射");
            }
            // 兼容旧版 targetField -> header 保存方向，统一输出为前端可视化映射使用的 header -> targetField。
            if (!allowedFields.contains(targetField) && allowedFields.contains(sourceHeader)) {
                String legacyHeader = targetField;
                targetField = sourceHeader;
                sourceHeader = legacyHeader;
            }
            if (!allowedFields.contains(targetField)) {
                throw new IllegalArgumentException("字段映射不在导入模板白名单内");
            }
            normalizedMapping.put(sourceHeader, targetField);
            if (!targetFields.contains(targetField)) {
                targetFields.add(targetField);
            }
        }
        return row("objectType", definition.objectType, "fieldMapping", normalizedMapping,
                "targetFields", targetFields);
    }

    /**
     * 构造单个字段模板行，字典和阶段选项来自租户配置中心，缺失时保持空列表。
     */
    private Map<String, Object> fieldRow(ImportFieldDefinition field, Map<String, Object> displayOverride,
                                         boolean requiredByRule, Long tenantId) {
        String displayName = displayOverride == null || displayOverride.get("displayName") == null
                ? field.displayName : String.valueOf(displayOverride.get("displayName"));
        boolean visible = displayOverride == null || !Boolean.FALSE.equals(displayOverride.get("visible"));
        Map<String, Object> row = row("fieldCode", field.fieldCode,
                "displayName", displayName,
                "required", field.required || requiredByRule,
                "dataType", field.dataType,
                "dictionaryType", field.dictionaryType,
                "stageGroup", field.stageGroup,
                "exampleValue", field.exampleValue,
                "description", field.description,
                "visible", visible);
        row.put("dictionaryItems", field.dictionaryType == null
                ? Collections.emptyList() : dictionaryItems(tenantId, field.dictionaryType));
        row.put("stageOptions", field.stageGroup == null
                ? Collections.emptyList() : stageOptions(tenantId, field.stageGroup));
        return row;
    }

    /**
     * 读取字段显示配置，只使用当前对象白名单内的字段覆盖展示名和可见性。
     */
    private Map<String, Map<String, Object>> fieldDisplayOverrides(Long tenantId, String objectType) {
        TenantFieldConfigService service = fieldConfigServiceProvider == null ? null : fieldConfigServiceProvider.getIfAvailable();
        if (service == null) {
            return new LinkedHashMap<>();
        }
        List<Map<String, Object>> rows;
        try {
            rows = service.listFields(tenantId, null, objectType);
        } catch (RuntimeException ex) {
            // 部分对象还没有列表字段配置入口，导入模板仍以自身白名单作为安全边界。
            return new LinkedHashMap<>();
        }
        Map<String, Map<String, Object>> overrides = new LinkedHashMap<>();
        if (rows == null) {
            return overrides;
        }
        for (Map<String, Object> field : rows) {
            if (field != null && field.get("fieldCode") != null) {
                overrides.put(String.valueOf(field.get("fieldCode")), field);
            }
        }
        return overrides;
    }

    /**
     * 读取字段必填规则，只将 active required 规则叠加为导入模板必填提示。
     */
    private Set<String> requiredRuleFields(Long tenantId, String objectType) {
        TenantFieldRuleService service = fieldRuleServiceProvider == null ? null : fieldRuleServiceProvider.getIfAvailable();
        if (service == null) {
            return new LinkedHashSet<>();
        }
        List<Map<String, Object>> rules;
        try {
            rules = service.rules(tenantId, objectType);
        } catch (RuntimeException ex) {
            // 字段规则服务尚未支持的对象不影响模板输出，后续对象导入服务仍需执行自身校验。
            return new LinkedHashSet<>();
        }
        Set<String> requiredFields = new LinkedHashSet<>();
        if (rules == null) {
            return requiredFields;
        }
        for (Map<String, Object> rule : rules) {
            if (rule == null) {
                continue;
            }
            if ("required".equals(rule.get("ruleType"))
                    && !"inactive".equals(rule.get("status"))
                    && rule.get("fieldCode") != null) {
                requiredFields.add(String.valueOf(rule.get("fieldCode")));
            }
        }
        return requiredFields;
    }

    /**
     * 查询租户字典项并过滤停用项，避免导入模板提示已禁用枚举。
     */
    private List<Map<String, Object>> dictionaryItems(Long tenantId, String dictionaryType) {
        TenantDictionaryConfigService service = dictionaryConfigServiceProvider == null
                ? null : dictionaryConfigServiceProvider.getIfAvailable();
        if (service == null) {
            return Collections.emptyList();
        }
        try {
            return enabledRows(service.dictionaryItems(tenantId, dictionaryType), "enabled");
        } catch (RuntimeException ex) {
            return Collections.emptyList();
        }
    }

    /**
     * 查询租户阶段项并过滤停用项，导入阶段校验后续以这些受控阶段编码为准。
     */
    private List<Map<String, Object>> stageOptions(Long tenantId, String stageGroup) {
        TenantStageConfigService service = stageConfigServiceProvider == null ? null : stageConfigServiceProvider.getIfAvailable();
        if (service == null) {
            return Collections.emptyList();
        }
        try {
            return enabledRows(service.stages(tenantId, stageGroup), "enabled");
        } catch (RuntimeException ex) {
            return Collections.emptyList();
        }
    }

    /**
     * 过滤配置中心返回的停用行，并复制为新列表避免调用方修改服务内部结构。
     */
    private List<Map<String, Object>> enabledRows(List<Map<String, Object>> rows, String enabledKey) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (rows == null) {
            return result;
        }
        for (Map<String, Object> row : rows) {
            if (row != null && !Boolean.FALSE.equals(row.get(enabledKey))) {
                result.add(new LinkedHashMap<>(row));
            }
        }
        return result;
    }

    /**
     * 按对象类型读取模板定义，所有对象类型先规范化为后端枚举。
     */
    private ImportObjectDefinition definition(String objectType) {
        String normalized = normalizeObjectType(objectType);
        ImportObjectDefinition definition = definitions.get(normalized);
        if (definition == null) {
            throw new IllegalArgumentException("导入对象类型无效");
        }
        return definition;
    }

    /**
     * 规范化导入对象类型，兼容 follow 简写但不接受任意对象名。
     */
    private String normalizeObjectType(Object value) {
        String objectType = requiredString(value, "导入对象类型不能为空").toLowerCase(Locale.ROOT);
        if ("follow".equals(objectType)) {
            objectType = "follow_record";
        }
        if (!definitions.containsKey(objectType)) {
            throw new IllegalArgumentException("导入对象类型无效");
        }
        return objectType;
    }

    /**
     * 注册首版受控导入对象和字段定义，后续预检和正式导入都必须复用这些字段编码。
     */
    private void registerDefinitions() {
        register(new ImportObjectDefinition("customer", "客户", "客户基础资料导入", Arrays.asList(
                field("name", "客户名称", true, "string", null, null, "未来科技有限公司", "租户内客户名称，后续用于重复检测"),
                field("customerLevel", "客户等级", false, "dictionary", "customer_level", null, "vip", "客户等级字典编码"),
                field("source", "客户来源", false, "dictionary", "customer_source", null, "manual", "客户来源字典编码"),
                field("ownerUserId", "负责人", false, "user_id", null, null, "1001", "负责人用户ID或后续映射后的成员编号"),
                field("lifecycleStage", "生命周期", false, "stage", null, "customer_lifecycle", "active", "客户生命周期阶段编码"),
                field("phone", "手机号", false, "phone", null, null, "13800000001", "客户联系电话"),
                field("email", "邮箱", false, "email", null, null, "contact@example.com", "客户联系邮箱"),
                field("address", "地址", false, "string", null, null, "上海市浦东新区", "客户地址"),
                field("remark", "备注", false, "text", null, null, "首批迁入客户", "客户备注"))));
        register(new ImportObjectDefinition("contact", "联系人", "联系人及客户关联导入", Arrays.asList(
                field("customerName", "客户名称", true, "string", null, null, "未来科技有限公司", "用于关联已有客户"),
                field("customerNo", "客户编号", false, "string", null, null, "CUST-001", "客户编号，可替代客户名称关联"),
                field("name", "联系人姓名", true, "string", null, null, "张三", "联系人姓名"),
                field("phone", "手机号", false, "phone", null, null, "13800000001", "联系人手机号"),
                field("email", "邮箱", false, "email", null, null, "zhangsan@example.com", "联系人邮箱"),
                field("title", "职务", false, "string", null, null, "采购经理", "联系人职务"),
                field("department", "部门", false, "string", null, null, "采购部", "联系人部门"),
                field("remark", "备注", false, "text", null, null, "关键联系人", "联系人备注"))));
        register(new ImportObjectDefinition("lead", "线索", "销售线索导入", Arrays.asList(
                field("name", "线索姓名", true, "string", null, null, "李四", "线索联系人姓名"),
                field("company", "公司", false, "string", null, null, "星河软件", "线索公司名称"),
                field("source", "来源", true, "dictionary", "customer_source", null, "web_form", "线索来源字典编码"),
                field("phone", "手机号", false, "phone", null, null, "13800000002", "线索手机号"),
                field("email", "邮箱", false, "email", null, null, "lead@example.com", "线索邮箱"),
                field("ownerUserId", "负责人", false, "user_id", null, null, "1002", "负责人为空时后续按分配策略处理"),
                field("remark", "备注", false, "text", null, null, "官网咨询", "线索备注"))));
        register(new ImportObjectDefinition("opportunity", "商机", "商机历史数据导入", Arrays.asList(
                field("name", "商机名称", true, "string", null, null, "CRM升级项目", "商机名称"),
                field("customerName", "客户名称", true, "string", null, null, "未来科技有限公司", "用于关联已有客户"),
                field("customerNo", "客户编号", false, "string", null, null, "CUST-001", "客户编号，可替代客户名称关联"),
                field("ownerUserId", "负责人", true, "user_id", null, null, "1001", "商机负责人"),
                field("pipelineCode", "销售管道", false, "string", null, null, "default", "销售管道编码，未填写时使用默认管道"),
                field("stage", "阶段", true, "stage", null, "opportunity_stage", "qualified", "商机阶段编码"),
                field("amountCent", "金额", false, "amount_cent", null, null, "1200000", "商机金额，单位为分"),
                field("expectedCloseDate", "预计成交日期", false, "date", null, null, "2026-06-30", "预计成交日期"),
                field("source", "来源", false, "dictionary", "customer_source", null, "manual", "商机来源编码"),
                field("remark", "备注", false, "text", null, null, "历史商机", "商机备注"))));
        register(new ImportObjectDefinition("contract", "合同", "合同历史数据导入", Arrays.asList(
                field("contractNo", "合同编号", false, "string", null, null, "HT-2026-001", "为空时后续可按编号规则生成"),
                field("customerName", "客户名称", true, "string", null, null, "未来科技有限公司", "用于关联已有客户"),
                field("customerNo", "客户编号", false, "string", null, null, "CUST-001", "客户编号，可替代客户名称关联"),
                field("contractType", "合同类型", false, "dictionary", "contract_type", null, "new_sale", "合同类型字典编码"),
                field("amountCent", "金额", false, "amount_cent", null, null, "1200000", "合同金额，单位为分"),
                field("startDate", "开始日期", false, "date", null, null, "2026-01-01", "合同开始日期"),
                field("endDate", "结束日期", false, "date", null, null, "2026-12-31", "合同结束日期"),
                field("status", "状态", false, "stage", null, "contract_status", "active", "合同状态编码"),
                field("ownerUserId", "负责人", false, "user_id", null, null, "1001", "合同负责人"),
                field("remark", "备注", false, "text", null, null, "历史合同", "合同备注"))));
        register(new ImportObjectDefinition("ticket", "工单", "客户工单导入", Arrays.asList(
                field("title", "工单标题", true, "string", null, null, "系统登录异常", "工单标题"),
                field("customerName", "客户名称", true, "string", null, null, "未来科技有限公司", "用于关联已有客户"),
                field("ticketType", "类型", false, "dictionary", "ticket_type", null, "after_sale", "工单类型字典编码"),
                field("ticketStatus", "状态", false, "stage", null, "ticket_status", "open", "工单状态编码"),
                field("ownerUserId", "负责人", false, "user_id", null, null, "1003", "工单负责人"),
                field("createdAt", "创建时间", false, "datetime", null, null, "2026-06-01 10:00:00", "历史工单创建时间"),
                field("result", "处理结果", false, "text", null, null, "已远程协助处理", "历史处理结果"),
                field("priority", "优先级", false, "string", null, null, "normal", "工单优先级"))));
        register(new ImportObjectDefinition("visit", "拜访", "拜访计划和结果导入", Arrays.asList(
                field("customerName", "客户名称", true, "string", null, null, "未来科技有限公司", "用于关联已有客户"),
                field("contactName", "联系人姓名", false, "string", null, null, "张三", "可选关联联系人"),
                field("visitType", "拜访类型", false, "dictionary", "visit_type", null, "onsite", "拜访类型字典编码"),
                field("plannedAt", "拜访时间", true, "datetime", null, null, "2026-06-01 14:00:00", "拜访计划或历史发生时间"),
                field("purpose", "拜访目的", false, "string", null, null, "需求沟通", "拜访目的"),
                field("visitResult", "拜访结果", false, "text", null, null, "确认采购计划", "拜访结果摘要"),
                field("ownerUserId", "负责人", false, "user_id", null, null, "1001", "拜访负责人"),
                field("remark", "备注", false, "text", null, null, "历史拜访", "拜访备注"))));
        register(new ImportObjectDefinition("follow_record", "跟进记录", "客户或联系人跟进记录导入", Arrays.asList(
                field("customerName", "客户名称", true, "string", null, null, "未来科技有限公司", "用于关联已有客户"),
                field("contactName", "联系人姓名", false, "string", null, null, "张三", "可选关联联系人"),
                field("followedAt", "跟进时间", true, "datetime", null, null, "2026-06-01 15:00:00", "历史跟进发生时间"),
                field("followType", "跟进方式", false, "string", null, null, "phone", "跟进方式编码或说明"),
                field("content", "跟进内容", true, "text", null, null, "电话确认采购计划", "跟进内容"),
                field("nextFollowAt", "下次跟进时间", false, "datetime", null, null, "2026-06-08 10:00:00", "下次跟进提醒时间"),
                field("ownerUserId", "负责人", false, "user_id", null, null, "1001", "跟进负责人"))));
    }

    /**
     * 注册导入对象定义，并保持插入顺序作为模板展示顺序。
     */
    private void register(ImportObjectDefinition definition) {
        definitions.put(definition.objectType, definition);
    }

    /**
     * 创建字段定义，所有字段编码都是后续预检和导入服务的白名单来源。
     */
    private ImportFieldDefinition field(String fieldCode, String displayName, boolean required, String dataType,
                                        String dictionaryType, String stageGroup,
                                        String exampleValue, String description) {
        return new ImportFieldDefinition(fieldCode, displayName, required, dataType,
                dictionaryType, stageGroup, exampleValue, description);
    }

    /**
     * 校验正整数参数，导入模板必须绑定服务端可信租户编号。
     */
    private void requirePositive(Long value, String message) {
        if (value == null || value <= 0L) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取必填字符串参数，统一清理空白并返回中文错误。
     */
    private String requiredString(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 构造接口返回 Map，保持模板输出结构稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 导入对象定义，保存对象名称、说明和字段白名单。
     */
    private static class ImportObjectDefinition {
        private final String objectType;
        private final String objectName;
        private final String description;
        private final List<ImportFieldDefinition> fields;

        /**
         * 创建导入对象定义，字段列表按模板展示顺序保存。
         */
        private ImportObjectDefinition(String objectType, String objectName, String description,
                                       List<ImportFieldDefinition> fields) {
            this.objectType = objectType;
            this.objectName = objectName;
            this.description = description;
            this.fields = fields;
        }
    }

    /**
     * 导入字段定义，提供预检需要的类型、字典、阶段和示例说明。
     */
    private static class ImportFieldDefinition {
        private final String fieldCode;
        private final String displayName;
        private final boolean required;
        private final String dataType;
        private final String dictionaryType;
        private final String stageGroup;
        private final String exampleValue;
        private final String description;

        /**
         * 创建导入字段定义，字段编码必须是后端受控业务字段。
         */
        private ImportFieldDefinition(String fieldCode, String displayName, boolean required, String dataType,
                                      String dictionaryType, String stageGroup,
                                      String exampleValue, String description) {
            this.fieldCode = fieldCode;
            this.displayName = displayName;
            this.required = required;
            this.dataType = dataType;
            this.dictionaryType = dictionaryType;
            this.stageGroup = stageGroup;
            this.exampleValue = exampleValue;
            this.description = description;
        }
    }
}
