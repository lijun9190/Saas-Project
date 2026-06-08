package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.tenant.mapper.PilotReleaseGateMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PilotReleaseGate;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.support.PlatformAuditWriter;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 试点发布门禁服务，负责平台侧初始化、检查和豁免准商业试点准入项。
 */
@Service
public class PilotReleaseGateService {
    private static final List<String> GATE_ITEMS = Arrays.asList(
            "tenant_initialization",
            "configuration_completion",
            "data_import",
            "permission_assignment",
            "system_health",
            "security_ops",
            "backup_drill_record",
            "core_flow_validation"
    );
    private static final List<String> GATE_STATUSES = Arrays.asList(
            "unchecked",
            "passed",
            "warning",
            "blocked",
            "waived"
    );

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PilotReleaseGateMapper> gateMapperProvider;
    private final PlatformAuditWriter platformAuditWriter;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入门禁服务依赖，平台权限、租户存在性和审计写入都在服务端统一处理。
     */
    @Autowired
    public PilotReleaseGateService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                   ObjectProvider<PilotReleaseGateMapper> gateMapperProvider,
                                   ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                   RbacPermissionService rbacPermissionService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.gateMapperProvider = gateMapperProvider;
        this.platformAuditWriter = new PlatformAuditWriter(auditLogMapperProvider);
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 初始化或补齐租户试点发布门禁项，缺失项按未检查状态创建，不覆盖已有检查结论。
     */
    @Transactional(rollbackFor = Exception.class)
    public List<Map<String, Object>> ensureGateChecklist(Long actorUserId, String actorRoleScope,
                                                         String actorRoleCode, Long tenantId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        PilotReleaseGateMapper gateMapper = requireGateMapper();
        Map<String, PilotReleaseGate> existingByItem = currentGateMap(gateMapper, tenant.getId());
        List<PilotReleaseGate> orderedGates = new ArrayList<>();
        int createdCount = 0;
        for (String gateItem : GATE_ITEMS) {
            PilotReleaseGate gate = existingByItem.get(gateItem);
            if (gate == null) {
                gate = new PilotReleaseGate(null, tenant.getId(), gateItem);
                gateMapper.insert(gate);
                createdCount++;
            }
            orderedGates.add(gate);
        }
        if (createdCount > 0) {
            writeGateAudit(actorUserId, tenant.getId(), "pilot_release_gate.initialized",
                    "初始化试点发布门禁，新增项数=" + createdCount);
        }
        return gateRows(orderedGates);
    }

    /**
     * 查询租户当前试点发布门禁项，返回平台工作台可直接使用的只读字段。
     */
    public List<Map<String, Object>> gateChecklist(String actorRoleScope, String actorRoleCode, Long tenantId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        return gateRows(currentGateRows(requireGateMapper(), tenant.getId()));
    }

    /**
     * 更新单个门禁项状态，阻塞和豁免状态会执行额外必填校验并写入平台审计。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateGateStatus(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                                Long tenantId, Long gateId, Map<String, Object> body) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        PilotReleaseGateMapper gateMapper = requireGateMapper();
        PilotReleaseGate gate = requireTenantGate(gateMapper, tenant.getId(), gateId);
        String status = normalizeStatus(firstPresent(body, "status", "gateStatus"));
        if ("unchecked".equals(status)) {
            gate.resetUnchecked();
        } else if ("waived".equals(status)) {
            markWaived(actorUserId, gate, body);
        } else {
            markChecked(actorUserId, gate, status, body);
        }
        gateMapper.updateById(gate);
        writeGateAudit(actorUserId, tenant.getId(), "pilot_release_gate.status_changed",
                "门禁项 " + gate.getGateItem() + " 状态更新为 " + status
                        + "；发布门禁仅用于内部试点准入判断，不触发生产部署、计费或外部通知");
        return gateRow(gate);
    }

    /**
     * 将门禁状态标记为通过、警告或阻塞，阻塞状态必须保留阻塞原因。
     */
    private void markChecked(Long actorUserId, PilotReleaseGate gate, String status, Map<String, Object> body) {
        String blockReason = null;
        if ("blocked".equals(status)) {
            blockReason = requiredText(firstPresent(body, "blockReason", "reason"), "阻塞原因不能为空");
        }
        String passRemark = optionalLimitedText(firstPresent(body, "passRemark", "remark"));
        gate.markStatus(status, actorUserId, blockReason, passRemark);
    }

    /**
     * 将门禁状态标记为豁免，豁免必须有原因、审批人和未来有效期。
     */
    private void markWaived(Long actorUserId, PilotReleaseGate gate, Map<String, Object> body) {
        String waiverReason = requiredText(firstPresent(body, "waiverReason", "reason"), "豁免原因不能为空");
        Long approvedBy = requiredLong(firstPresent(body, "waiverApprovedByUserId", "approvedByUserId"),
                "豁免审批人不能为空");
        LocalDateTime validUntil = requiredFutureTime(firstPresent(body, "waiverValidUntil", "validUntil"),
                "豁免有效期不能为空");
        String passRemark = optionalLimitedText(firstPresent(body, "passRemark", "remark"));
        gate.markWaived(actorUserId, waiverReason, approvedBy, validUntil, passRemark);
    }

    /**
     * 读取当前租户全部门禁项并按数据库返回顺序保留，查询接口不自动补写数据。
     */
    private List<PilotReleaseGate> currentGateRows(PilotReleaseGateMapper gateMapper, Long tenantId) {
        List<PilotReleaseGate> gates = gateMapper.selectList(new QueryWrapper<PilotReleaseGate>()
                .eq("tenant_id", tenantId)
                .orderByAsc("id"));
        return gates == null ? new ArrayList<>() : gates;
    }

    /**
     * 读取当前租户已有门禁项，按门禁项编码索引，便于初始化时只补缺失项。
     */
    private Map<String, PilotReleaseGate> currentGateMap(PilotReleaseGateMapper gateMapper, Long tenantId) {
        Map<String, PilotReleaseGate> byItem = new LinkedHashMap<>();
        List<PilotReleaseGate> gates = gateMapper.selectList(new QueryWrapper<PilotReleaseGate>()
                .eq("tenant_id", tenantId));
        if (gates == null) {
            return byItem;
        }
        for (PilotReleaseGate gate : gates) {
            if (gate != null && GATE_ITEMS.contains(gate.getGateItem())) {
                byItem.put(gate.getGateItem(), gate);
            }
        }
        return byItem;
    }

    /**
     * 查询并校验门禁记录必须属于当前租户，防止平台请求用其他租户门禁编号越权放行。
     */
    private PilotReleaseGate requireTenantGate(PilotReleaseGateMapper gateMapper, Long tenantId, Long gateId) {
        if (gateId == null) {
            throw new IllegalArgumentException("门禁ID不能为空");
        }
        PilotReleaseGate gate = gateMapper.selectById(gateId);
        if (gate == null) {
            throw new IllegalArgumentException("门禁记录不存在");
        }
        if (!tenantId.equals(gate.getTenantId())) {
            throw new AccessDeniedException("无权操作其他租户的试点发布门禁");
        }
        if (!GATE_ITEMS.contains(gate.getGateItem())) {
            throw new IllegalArgumentException("门禁项不合法");
        }
        return gate;
    }

    /**
     * 校验调用者必须来自平台后台，并具备平台租户管理权限。
     */
    private void requirePlatformTenantManagePermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("当前角色无权访问试点发布门禁");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), "platform.tenant.manage");
    }

    /**
     * 查询并校验目标租户存在，门禁记录必须绑定真实企业租户。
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
     * 校验门禁状态枚举，避免任意文本污染试点发布准入判断。
     */
    private String normalizeStatus(Object value) {
        String status = requiredText(value, "门禁状态不能为空");
        if (!GATE_STATUSES.contains(status)) {
            throw new IllegalArgumentException("门禁状态不合法");
        }
        return status;
    }

    /**
     * 读取必填文本并限制长度，适配门禁备注和原因字段。
     */
    private String requiredText(Object value, String message) {
        String text = optionalLimitedText(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 读取可选文本并限制最大长度，避免备注字段超出数据库定义。
     */
    private String optionalLimitedText(Object value) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        if (text.length() > 500) {
            throw new IllegalArgumentException("门禁备注或原因不能超过500个字符");
        }
        return text;
    }

    /**
     * 读取必填用户编号，豁免审批人必须可追溯到平台用户。
     */
    private Long requiredLong(Object value, String message) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取必填未来时间，过期豁免不能支撑试点准入判断。
     */
    private LocalDateTime requiredFutureTime(Object value, String message) {
        LocalDateTime time = parseTime(value, message);
        if (!time.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("豁免有效期必须晚于当前时间");
        }
        return time;
    }

    /**
     * 将请求时间解析为 LocalDateTime，兼容前端传入的 ISO 字符串或空格分隔字符串。
     */
    private LocalDateTime parseTime(Object value, String message) {
        if (value instanceof LocalDateTime) {
            return (LocalDateTime) value;
        }
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        try {
            return LocalDateTime.parse(text.replace(" ", "T"));
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("豁免有效期格式不正确");
        }
    }

    /**
     * 从请求体中读取第一个存在的字段，兼容前端字段命名调整。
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
     * 将空白文本规整为空值，避免权限和状态字段出现空字符串。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 写入平台门禁审计，详情明确该动作不触发真实生产发布。
     */
    private void writeGateAudit(Long actorUserId, Long tenantId, String action, String detail) {
        platformAuditWriter.write(actorUserId, action, "平台租户 " + tenantId + " " + detail);
    }

    /**
     * 获取租户 Mapper，门禁必须绑定真实企业租户。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            throw new IllegalStateException("租户查询组件不可用");
        }
        return tenantMapper;
    }

    /**
     * 获取试点发布门禁 Mapper，状态流转必须真实写入门禁表。
     */
    private PilotReleaseGateMapper requireGateMapper() {
        PilotReleaseGateMapper mapper = gateMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("试点发布门禁组件不可用");
        }
        return mapper;
    }

    /**
     * 将门禁模型列表转换为接口返回行。
     */
    private List<Map<String, Object>> gateRows(List<PilotReleaseGate> gates) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (gates == null) {
            return rows;
        }
        for (PilotReleaseGate gate : gates) {
            rows.add(gateRow(gate));
        }
        return rows;
    }

    /**
     * 将门禁模型转换为平台只读字段，避免上层直接依赖数据库模型。
     */
    private Map<String, Object> gateRow(PilotReleaseGate gate) {
        return row(
                "id", gate.getId(),
                "tenantId", gate.getTenantId(),
                "gateItem", gate.getGateItem(),
                "status", gate.getStatus(),
                "checkedByUserId", gate.getCheckedByUserId(),
                "checkedAt", gate.getCheckedAt(),
                "blockReason", gate.getBlockReason(),
                "passRemark", gate.getPassRemark(),
                "waiverReason", gate.getWaiverReason(),
                "waiverApprovedByUserId", gate.getWaiverApprovedByUserId(),
                "waiverValidUntil", gate.getWaiverValidUntil(),
                "createdAt", gate.getCreatedAt(),
                "updatedAt", gate.getUpdatedAt()
        );
    }

    /**
     * 构造保持插入顺序的返回行，便于前端和单元测试稳定读取字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
