package com.aicode.saas.service;

import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户业务化配置元数据服务，向前端输出可渲染表单、影响范围和安全边界说明。
 */
@Service
public class TenantBusinessConfigMetadataService {

    /**
     * 查询当前角色可见的配置中心元数据，返回业务名称、控件类型、范围、权限和禁止能力。
     */
    public Map<String, Object> metadata(String space, String roleCode) {
        return row(
                "space", space,
                "roleCode", roleCode,
                "groups", Arrays.asList(stageGroup(), fieldGroup(), numberingGroup(), businessRuleGroup()),
                "security", row(
                        "viewPermission", "crm.config.view",
                        "managePermission", "crm.config.manage",
                        "restorePermission", "crm.config.restore",
                        "allowSql", false,
                        "allowScript", false,
                        "allowDynamicDbField", false,
                        "whitelistRequired", true,
                        "auditRequired", true
                )
        );
    }

    /**
     * 阶段配置元数据，阶段组和阶段类型都由服务端白名单控制。
     */
    private Map<String, Object> stageGroup() {
        return row(
                "configCategory", "stage",
                "displayName", "阶段配置",
                "description", "维护销售阶段、客户生命周期、工单状态和合同状态",
                "viewPermission", "crm.config.view",
                "managePermission", "crm.config.manage",
                "restorePermission", "crm.config.restore",
                "restorable", true,
                "impactScope", "影响后续对象状态流转、阶段筛选和工作台统计，不改写历史记录",
                "fields", Arrays.asList(
                        field("stageGroup", "阶段分组", "select", Arrays.asList("opportunity_stage",
                                "customer_lifecycle", "ticket_status", "contract_status")),
                        field("stageName", "阶段名称", "text", null),
                        field("stageType", "阶段类型", "select", Arrays.asList("open", "won", "lost", "closed")),
                        numberField("sortOrder", "排序", 0, 999)
                )
        );
    }

    /**
     * 字段显示和表单规则元数据，字段编码只作为后端白名单标识，不作为管理员主输入。
     */
    private Map<String, Object> fieldGroup() {
        return row(
                "configCategory", "field",
                "displayName", "字段显示与必填",
                "description", "维护列表字段、字段显隐、必填和只读提示",
                "viewPermission", "crm.config.view",
                "managePermission", "crm.config.manage",
                "restorePermission", "crm.config.restore",
                "restorable", true,
                "impactScope", "影响后续表单提示、列表展示和后端字段白名单校验",
                "fields", Arrays.asList(
                        field("objectType", "业务对象", "select", Arrays.asList("customer", "lead",
                                "opportunity", "contract", "ticket")),
                        field("fieldCode", "字段", "whitelist-select", null),
                        field("ruleType", "表单规则", "select", Arrays.asList("required", "readonly", "visibility")),
                        field("scope", "生效范围", "select", Arrays.asList("tenant", "user"))
                )
        );
    }

    /**
     * 编号规则元数据，前缀、日期片段和序列位数均由后端范围校验。
     */
    private Map<String, Object> numberingGroup() {
        return row(
                "configCategory", "numbering",
                "displayName", "编号规则",
                "description", "维护客户、合同、工单和拜访计划的自动编号",
                "viewPermission", "crm.config.view",
                "managePermission", "crm.config.manage",
                "restorePermission", "crm.config.restore",
                "restorable", true,
                "impactScope", "影响后续新建业务对象编号，不改写历史编号",
                "fields", Arrays.asList(
                        field("objectType", "编号对象", "select", Arrays.asList("customer", "contract",
                                "ticket", "visit_plan")),
                        field("prefix", "编号前缀", "text", null),
                        field("datePattern", "日期片段", "select", Arrays.asList("yyyyMMdd", "yyyyMM", "yyyy")),
                        numberField("minWidth", "序列位数", 2, 12)
                )
        );
    }

    /**
     * 业务规则元数据，数值范围和枚举值由业务规则服务二次校验。
     */
    private Map<String, Object> businessRuleGroup() {
        return row(
                "configCategory", "business_rule",
                "displayName", "业务规则",
                "description", "维护公海、续约、客户沉睡和附件大小等业务阈值",
                "viewPermission", "crm.config.view",
                "managePermission", "crm.config.manage",
                "restorePermission", "crm.config.restore",
                "restorable", true,
                "impactScope", "影响后续规则计算、新建记录和工作台提示，不改写历史业务记录",
                "fields", Arrays.asList(
                        numberField("public_pool_recycle_days", "公海回收天数", 1, 365),
                        numberField("public_pool_claim_limit", "公海领取上限", 1, 500),
                        numberField("renewal_reminder_days", "续约提醒天数", 1, 180),
                        field("default_goal_period", "经营目标默认周期", "select", Arrays.asList("month", "quarter"))
                )
        );
    }

    /**
     * 创建普通表单字段元数据，选项为空时表示由当前业务数据或后端白名单提供。
     */
    private Map<String, Object> field(String fieldCode, String displayName, String inputType, List<String> options) {
        return row(
                "fieldCode", fieldCode,
                "displayName", displayName,
                "inputType", inputType,
                "options", options,
                "required", true
        );
    }

    /**
     * 创建数值型表单字段元数据，前端用范围提示，后端仍执行最终校验。
     */
    private Map<String, Object> numberField(String fieldCode, String displayName, int minValue, int maxValue) {
        Map<String, Object> field = field(fieldCode, displayName, "number", null);
        field.put("minValue", minValue);
        field.put("maxValue", maxValue);
        return field;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
