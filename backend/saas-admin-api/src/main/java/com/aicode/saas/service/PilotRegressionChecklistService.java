package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.tenant.mapper.PilotIssueMapper;
import com.aicode.saas.module.tenant.mapper.PilotRegressionChecklistItemMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PilotIssue;
import com.aicode.saas.module.tenant.model.PilotRegressionChecklistItem;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.support.PilotFeedbackIssueValidator;
import com.aicode.saas.service.support.PlatformAuditWriter;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 试点发布回归清单服务，负责按租户和版本初始化、查询和更新人工回归检查项。
 */
@Service
public class PilotRegressionChecklistService {
    private static final List<ChecklistDefinition> DEFAULT_ITEMS = defaultItems();

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PilotRegressionChecklistItemMapper> checklistMapperProvider;
    private final ObjectProvider<PilotIssueMapper> issueMapperProvider;
    private final PlatformAuditWriter platformAuditWriter;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入回归清单服务依赖，租户校验、问题关联校验和审计写入由服务层统一处理。
     */
    public PilotRegressionChecklistService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                           ObjectProvider<PilotRegressionChecklistItemMapper> checklistMapperProvider,
                                           ObjectProvider<PilotIssueMapper> issueMapperProvider,
                                           ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                           RbacPermissionService rbacPermissionService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.checklistMapperProvider = checklistMapperProvider;
        this.issueMapperProvider = issueMapperProvider;
        this.platformAuditWriter = new PlatformAuditWriter(auditLogMapperProvider);
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 初始化指定租户和版本的固定回归清单，已存在的清单项不会重复创建。
     */
    @Transactional(rollbackFor = Exception.class)
    public List<Map<String, Object>> initializeChecklist(Long actorUserId, String actorRoleScope,
                                                         String actorRoleCode, Long tenantId, String versionNo) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        String normalizedVersionNo = versionNo(versionNo);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ChecklistDefinition definition : DEFAULT_ITEMS) {
            PilotRegressionChecklistItem item = requireChecklistMapper().selectOne(new QueryWrapper<PilotRegressionChecklistItem>()
                    .eq("tenant_id", tenant.getId())
                    .eq("version_no", normalizedVersionNo)
                    .eq("checklist_item", definition.code)
                    .last("limit 1"));
            if (item == null) {
                item = new PilotRegressionChecklistItem(null, tenant.getId(), normalizedVersionNo,
                        definition.code, definition.name);
                requireChecklistMapper().insert(item);
            }
            rows.add(checklistRow(item));
        }
        platformAuditWriter.write(actorUserId, "pilot_regression_checklist.initialized",
                "初始化试点发布回归清单 tenantId=" + tenant.getId() + "，versionNo=" + normalizedVersionNo);
        return rows;
    }

    /**
     * 查询指定租户和版本的回归清单项。
     */
    public List<Map<String, Object>> checklistRows(String actorRoleScope, String actorRoleCode,
                                                   Long tenantId, String versionNo) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        List<PilotRegressionChecklistItem> items = requireChecklistMapper().selectList(new QueryWrapper<PilotRegressionChecklistItem>()
                .eq("tenant_id", tenant.getId())
                .eq("version_no", versionNo(versionNo))
                .orderByAsc("id"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (items != null) {
            for (PilotRegressionChecklistItem item : items) {
                rows.add(checklistRow(item));
            }
        }
        return rows;
    }

    /**
     * 更新回归清单项状态；失败项必须关联同租户试点问题。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateChecklistItem(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                                   Long tenantId, Long checklistItemId, Map<String, Object> body) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        PilotRegressionChecklistItem item = requireChecklistItem(tenant.getId(), checklistItemId);
        String status = status(PilotFeedbackIssueValidator.firstPresent(body, "status"));
        String remark = PilotFeedbackIssueValidator.optionalSafeText(
                PilotFeedbackIssueValidator.firstPresent(body, "remark"), 1000);
        Long issueId = PilotFeedbackIssueValidator.optionalLong(
                PilotFeedbackIssueValidator.firstPresent(body, "issueId", "linkedIssueId"), "问题ID不合法");
        if ("failed".equals(status) && issueId == null) {
            throw new IllegalArgumentException("失败项必须关联问题记录");
        }
        if (issueId != null) {
            requireSameTenantIssue(tenant.getId(), issueId);
        }
        item.updateStatus(status, remark, issueId, actorUserId);
        requireChecklistMapper().updateById(item);
        platformAuditWriter.write(actorUserId, "pilot_regression_checklist.item_updated",
                "更新试点发布回归清单 tenantId=" + tenant.getId() + "，versionNo=" + item.getVersionNo()
                        + "，item=" + item.getChecklistItem() + "，status=" + status);
        return checklistRow(item);
    }

    /**
     * 构造固定回归清单项，覆盖准商业试点发布前后必须人工确认的业务范围。
     */
    private static List<ChecklistDefinition> defaultItems() {
        List<ChecklistDefinition> items = new ArrayList<>();
        items.add(new ChecklistDefinition("login", "登录"));
        items.add(new ChecklistDefinition("permission", "权限"));
        items.add(new ChecklistDefinition("customer", "客户"));
        items.add(new ChecklistDefinition("lead", "线索"));
        items.add(new ChecklistDefinition("opportunity", "商机"));
        items.add(new ChecklistDefinition("contract", "合同"));
        items.add(new ChecklistDefinition("ticket", "工单"));
        items.add(new ChecklistDefinition("attachment", "附件"));
        items.add(new ChecklistDefinition("automation", "自动化"));
        items.add(new ChecklistDefinition("report_export", "报表导出"));
        items.add(new ChecklistDefinition("import_rollback", "导入回滚"));
        items.add(new ChecklistDefinition("platform_ops", "平台运营"));
        return items;
    }

    /**
     * 将回归清单项转换为前端和测试稳定读取的字段。
     */
    private Map<String, Object> checklistRow(PilotRegressionChecklistItem item) {
        return row(
                "id", item.getId(),
                "tenantId", item.getTenantId(),
                "versionNo", item.getVersionNo(),
                "checklistItem", item.getChecklistItem(),
                "itemName", item.getItemName(),
                "status", item.getStatus(),
                "remark", item.getRemark(),
                "linkedIssueId", item.getLinkedIssueId(),
                "checkedByUserId", item.getCheckedByUserId(),
                "checkedAt", item.getCheckedAt()
        );
    }

    /**
     * 校验平台调用者必须具备租户管理权限。
     */
    private void requirePlatformTenantManagePermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(PilotFeedbackIssueValidator.optionalString(actorRoleScope))) {
            throw new AccessDeniedException("当前角色无权维护试点发布回归清单");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform",
                PilotFeedbackIssueValidator.optionalString(actorRoleCode), "platform.tenant.manage");
    }

    /**
     * 查询并校验租户存在，回归清单必须绑定真实租户。
     */
    private Tenant requireTenant(Long tenantId) {
        if (tenantId == null) {
            throw new IllegalArgumentException("租户ID不能为空");
        }
        Tenant tenant = requireTenantMapper().selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        return tenant;
    }

    /**
     * 查询并校验清单项归属当前租户，避免跨租户修改回归结果。
     */
    private PilotRegressionChecklistItem requireChecklistItem(Long tenantId, Long itemId) {
        if (itemId == null) {
            throw new IllegalArgumentException("清单项ID不能为空");
        }
        PilotRegressionChecklistItem item = requireChecklistMapper().selectById(itemId);
        if (item == null) {
            throw new IllegalArgumentException("清单项不存在");
        }
        if (!tenantId.equals(item.getTenantId())) {
            throw new AccessDeniedException("无权修改其他租户的回归清单");
        }
        return item;
    }

    /**
     * 校验关联问题必须属于当前租户，失败项不能关联其他租户的问题。
     */
    private void requireSameTenantIssue(Long tenantId, Long issueId) {
        PilotIssue issue = requireIssueMapper().selectById(issueId);
        if (issue == null) {
            throw new IllegalArgumentException("关联问题不存在");
        }
        if (!tenantId.equals(issue.getTenantId())) {
            throw new AccessDeniedException("无权关联其他租户的问题");
        }
    }

    /**
     * 校验版本号非空，按当前试点版本记录的可读版本号保存。
     */
    private String versionNo(String value) {
        String text = PilotFeedbackIssueValidator.optionalString(value);
        if (text == null || text.length() > 32) {
            throw new IllegalArgumentException("版本号不能为空");
        }
        return text;
    }

    /**
     * 校验回归清单状态枚举，避免前后端出现不同口径。
     */
    private String status(Object value) {
        String status = PilotFeedbackIssueValidator.optionalString(value);
        if ("pending".equals(status) || "passed".equals(status) || "failed".equals(status)
                || "skipped".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("回归清单状态不受支持");
    }

    /**
     * 获取租户 Mapper。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper mapper = tenantMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户查询组件不可用");
        }
        return mapper;
    }

    /**
     * 获取回归清单 Mapper。
     */
    private PilotRegressionChecklistItemMapper requireChecklistMapper() {
        PilotRegressionChecklistItemMapper mapper = checklistMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("回归清单组件不可用");
        }
        return mapper;
    }

    /**
     * 获取试点问题 Mapper。
     */
    private PilotIssueMapper requireIssueMapper() {
        PilotIssueMapper mapper = issueMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("试点问题组件不可用");
        }
        return mapper;
    }

    /**
     * 构造保持插入顺序的返回行。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 固定回归清单定义。
     */
    private static class ChecklistDefinition {
        private final String code;
        private final String name;

        /**
         * 创建固定回归项定义。
         */
        private ChecklistDefinition(String code, String name) {
            this.code = code;
            this.name = name;
        }
    }
}
