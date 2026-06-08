package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.tenant.mapper.PilotReleaseVersionMapper;
import com.aicode.saas.module.tenant.mapper.PilotTenantVersionHistoryMapper;
import com.aicode.saas.module.tenant.mapper.PilotTenantVersionStateMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PilotReleaseVersion;
import com.aicode.saas.module.tenant.model.PilotTenantVersionHistory;
import com.aicode.saas.module.tenant.model.PilotTenantVersionState;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.support.ConsoleAuditDetailSanitizer;
import com.aicode.saas.service.support.PlatformAuditWriter;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 试点版本发布服务，负责平台侧记录版本发布、适用租户和租户当前版本升级历史。
 */
@Service
public class PilotReleaseVersionService {
    private static final Pattern VERSION_NO_PATTERN = Pattern.compile("^\\d+\\.\\d+\\.\\d+([-.][A-Za-z0-9][A-Za-z0-9.-]*)?$");
    private static final List<String> SENSITIVE_TEXT_MARKERS = Arrays.asList(
            "jdbc:", "mysql://", "postgresql://", "mongodb://", "redis://",
            "exception", "stacktrace", "traceback", " at com.", " at org.", " at java."
    );

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PilotReleaseVersionMapper> versionMapperProvider;
    private final ObjectProvider<PilotTenantVersionStateMapper> stateMapperProvider;
    private final ObjectProvider<PilotTenantVersionHistoryMapper> historyMapperProvider;
    private final PlatformAuditWriter platformAuditWriter;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入版本发布依赖，版本记录、租户版本状态、升级历史和平台审计由服务层统一维护。
     */
    public PilotReleaseVersionService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                      ObjectProvider<PilotReleaseVersionMapper> versionMapperProvider,
                                      ObjectProvider<PilotTenantVersionStateMapper> stateMapperProvider,
                                      ObjectProvider<PilotTenantVersionHistoryMapper> historyMapperProvider,
                                      ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                      RbacPermissionService rbacPermissionService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.versionMapperProvider = versionMapperProvider;
        this.stateMapperProvider = stateMapperProvider;
        this.historyMapperProvider = historyMapperProvider;
        this.platformAuditWriter = new PlatformAuditWriter(auditLogMapperProvider);
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 创建试点版本发布记录，并为每个适用租户更新当前版本与升级历史。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createReleaseVersion(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                                    Map<String, Object> body) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        String versionNo = normalizeVersionNo(firstPresent(body, "versionNo", "version"));
        LocalDate releaseDate = parseReleaseDate(firstPresent(body, "releaseDate", "releasedOn"));
        String changeSummary = releaseText(firstPresent(body, "changeSummary", "summary"),
                "变更摘要不能为空", 1000);
        String affectedModules = moduleText(firstPresent(body, "affectedModules", "modules"));
        String rollbackInstruction = releaseText(firstPresent(body, "rollbackInstruction", "rollback"),
                "回滚说明不能为空", 1000);
        List<Long> applicableTenantIds = tenantIds(firstPresent(body, "applicableTenantIds", "tenantIds"));
        requireTenants(applicableTenantIds);

        PilotReleaseVersion version = new PilotReleaseVersion(null, versionNo, releaseDate, changeSummary,
                affectedModules, rollbackInstruction, actorUserId, joinLongs(applicableTenantIds));
        requireVersionMapper().insert(version);
        for (Long tenantId : applicableTenantIds) {
            upgradeTenantVersion(actorUserId, tenantId, version);
        }
        writeVersionAudit(actorUserId, "pilot_release_version.created",
                "新增试点版本发布记录 versionNo=" + versionNo + "，适用租户数=" + applicableTenantIds.size()
                        + "；仅记录内部试点版本，不触发生产部署、计费或外部通知");
        return versionRow(version, applicableTenantIds);
    }

    /**
     * 查询单个租户当前试点版本和最近升级记录，返回平台工作台可展示的摘要字段。
     */
    public Map<String, Object> tenantVersionSummary(String actorRoleScope, String actorRoleCode, Long tenantId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        PilotTenantVersionState state = requireStateMapper().selectOne(new QueryWrapper<PilotTenantVersionState>()
                .eq("tenant_id", tenant.getId()));
        List<PilotTenantVersionHistory> histories = requireHistoryMapper().selectList(new QueryWrapper<PilotTenantVersionHistory>()
                .eq("tenant_id", tenant.getId())
                .orderByDesc("upgraded_at")
                .last("limit 5"));
        return row(
                "tenantId", tenant.getId(),
                "tenantName", tenant.getName(),
                "currentVersionNo", state == null ? null : state.getCurrentVersionNo(),
                "lastReleaseVersionId", state == null ? null : state.getLastReleaseVersionId(),
                "lastUpgradedAt", state == null ? null : state.getLastUpgradedAt(),
                "upgradedByUserId", state == null ? null : state.getUpgradedByUserId(),
                "recentUpgrades", recentUpgradeRows(histories)
        );
    }

    /**
     * 将租户升级到本次版本，已有状态走更新，首次纳入试点走创建，并统一记录升级历史。
     */
    private void upgradeTenantVersion(Long actorUserId, Long tenantId, PilotReleaseVersion version) {
        PilotTenantVersionStateMapper stateMapper = requireStateMapper();
        PilotTenantVersionState state = stateMapper.selectOne(new QueryWrapper<PilotTenantVersionState>()
                .eq("tenant_id", tenantId));
        String previousVersionNo = state == null ? null : state.getCurrentVersionNo();
        if (state == null) {
            stateMapper.insert(new PilotTenantVersionState(null, tenantId, version.getVersionNo(), version.getId(),
                    actorUserId));
        } else {
            state.upgradeTo(version.getVersionNo(), version.getId(), actorUserId);
            stateMapper.updateById(state);
        }
        requireHistoryMapper().insert(new PilotTenantVersionHistory(null, tenantId, version.getId(),
                previousVersionNo, version.getVersionNo(), actorUserId));
    }

    /**
     * 查询并校验所有适用租户存在，避免版本记录引用无效租户。
     */
    private void requireTenants(List<Long> tenantIds) {
        List<Tenant> tenants = requireTenantMapper().selectBatchIds(tenantIds);
        Set<Long> existingIds = tenants == null ? new LinkedHashSet<>() : tenants.stream()
                .filter(tenant -> tenant != null && tenant.getId() != null)
                .map(Tenant::getId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        for (Long tenantId : tenantIds) {
            if (!existingIds.contains(tenantId)) {
                throw new IllegalArgumentException("适用租户不存在");
            }
        }
    }

    /**
     * 查询并校验单个租户存在，租户版本摘要必须绑定真实租户。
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
     * 校验版本号为语义化数字格式，禁止任意发布名称进入版本记录。
     */
    private String normalizeVersionNo(Object value) {
        String versionNo = requiredText(value, "版本号不能为空", 32);
        if (!VERSION_NO_PATTERN.matcher(versionNo).matches()) {
            throw new IllegalArgumentException("版本号格式不合法");
        }
        return versionNo;
    }

    /**
     * 解析发布日期，前端必须传入 ISO 日期，避免模糊日期污染发布记录。
     */
    private LocalDate parseReleaseDate(Object value) {
        String text = requiredText(value, "发布日期不能为空", 32);
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("发布日期格式不正确");
        }
    }

    /**
     * 读取发布说明类文本，拒绝明显凭据、连接串和内部堆栈信息。
     */
    private String releaseText(Object value, String message, int limit) {
        String text = requiredText(value, message, limit);
        if (containsSensitiveReleaseText(text)) {
            throw new IllegalArgumentException("版本记录不得包含敏感配置、连接串或内部堆栈");
        }
        return text;
    }

    /**
     * 读取影响模块列表并转换为逗号分隔文本，模块名称同样不允许混入敏感内容。
     */
    private String moduleText(Object value) {
        List<String> modules = stringList(value, "影响模块不能为空");
        List<String> normalized = new ArrayList<>();
        for (String module : modules) {
            String text = requiredText(module, "影响模块不能为空", 64);
            if (containsSensitiveReleaseText(text)) {
                throw new IllegalArgumentException("影响模块不得包含敏感内容");
            }
            if (!normalized.contains(text)) {
                normalized.add(text);
            }
        }
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("影响模块不能为空");
        }
        return String.join(",", normalized);
    }

    /**
     * 识别发布记录中不允许保存的凭据关键词、数据库连接串和内部堆栈线索。
     */
    private boolean containsSensitiveReleaseText(String text) {
        if (text == null) {
            return false;
        }
        if (ConsoleAuditDetailSanitizer.containsSensitiveCredential(text)) {
            return true;
        }
        String loweredText = text.toLowerCase();
        for (String marker : SENSITIVE_TEXT_MARKERS) {
            if (loweredText.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 读取适用租户 ID 列表，按输入顺序去重并拒绝空列表。
     */
    private List<Long> tenantIds(Object value) {
        List<Object> rawValues = objectList(value, "适用租户不能为空");
        List<Long> tenantIds = new ArrayList<>();
        for (Object rawValue : rawValues) {
            Long tenantId = longValue(rawValue, "适用租户ID不合法");
            if (!tenantIds.contains(tenantId)) {
                tenantIds.add(tenantId);
            }
        }
        if (tenantIds.isEmpty()) {
            throw new IllegalArgumentException("适用租户不能为空");
        }
        return tenantIds;
    }

    /**
     * 将升级历史转换为平台展示字段，并通过发布记录补齐变更摘要。
     */
    private List<Map<String, Object>> recentUpgradeRows(List<PilotTenantVersionHistory> histories) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (histories == null) {
            return rows;
        }
        for (PilotTenantVersionHistory history : histories) {
            if (history == null) {
                continue;
            }
            PilotReleaseVersion version = history.getReleaseVersionId() == null
                    ? null : requireVersionMapper().selectById(history.getReleaseVersionId());
            rows.add(row(
                    "id", history.getId(),
                    "tenantId", history.getTenantId(),
                    "releaseVersionId", history.getReleaseVersionId(),
                    "previousVersionNo", history.getPreviousVersionNo(),
                    "versionNo", history.getVersionNo(),
                    "upgradedByUserId", history.getUpgradedByUserId(),
                    "upgradedAt", history.getUpgradedAt(),
                    "releaseDate", version == null ? null : version.getReleaseDate(),
                    "changeSummary", version == null ? null : safeReleaseText(version.getChangeSummary())
            ));
        }
        return rows;
    }

    /**
     * 输出历史发布说明时再次过滤敏感内容，兼容历史数据中可能存在的异常明细。
     */
    private String safeReleaseText(String text) {
        return containsSensitiveReleaseText(text) ? "[敏感发布说明已隐藏]" : text;
    }

    /**
     * 将版本发布模型转换为接口返回行，适用租户以数字列表返回给前端筛选。
     */
    private Map<String, Object> versionRow(PilotReleaseVersion version, List<Long> applicableTenantIds) {
        return row(
                "id", version.getId(),
                "versionNo", version.getVersionNo(),
                "releaseDate", version.getReleaseDate(),
                "changeSummary", version.getChangeSummary(),
                "affectedModules", Arrays.asList(version.getAffectedModules().split(",")),
                "rollbackInstruction", version.getRollbackInstruction(),
                "releasedByUserId", version.getReleasedByUserId(),
                "applicableTenantIds", applicableTenantIds,
                "createdAt", version.getCreatedAt()
        );
    }

    /**
     * 校验调用者必须来自平台后台，并具备平台租户管理权限。
     */
    private void requirePlatformTenantManagePermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("当前角色无权访问试点版本发布记录");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), "platform.tenant.manage");
    }

    /**
     * 写入平台版本审计，详情明确版本记录不触发真实发布链路。
     */
    private void writeVersionAudit(Long actorUserId, String action, String detail) {
        platformAuditWriter.write(actorUserId, action, detail);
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
     * 读取必填文本并限制最大长度，避免发布说明超出数据库字段定义。
     */
    private String requiredText(Object value, String message, int limit) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        if (text.length() > limit) {
            throw new IllegalArgumentException("文本长度不能超过" + limit + "个字符");
        }
        return text;
    }

    /**
     * 将对象读取为 Long，无法解析时按指定错误信息拒绝。
     */
    private Long longValue(Object value, String message) {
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
     * 将对象规整为字符串列表，兼容数组、集合和逗号分隔字符串。
     */
    private List<String> stringList(Object value, String message) {
        List<Object> objects = objectList(value, message);
        List<String> values = new ArrayList<>();
        for (Object object : objects) {
            String text = optionalString(object);
            if (text != null) {
                values.add(text);
            }
        }
        return values;
    }

    /**
     * 将对象规整为列表，兼容前端多选控件和逗号分隔输入。
     */
    private List<Object> objectList(Object value, String message) {
        if (value instanceof Iterable) {
            List<Object> values = new ArrayList<>();
            for (Object item : (Iterable<?>) value) {
                values.add(item);
            }
            return values;
        }
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return new ArrayList<>(Arrays.asList(text.split(",")));
    }

    /**
     * 将 Long 列表按逗号拼接，保持发布记录中适用租户范围可追溯。
     */
    private String joinLongs(List<Long> values) {
        return values.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    /**
     * 将空白文本规整为空值，避免角色、版本和说明字段出现空字符串。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 获取租户 Mapper，版本发布必须绑定真实企业租户。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper mapper = tenantMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户查询组件不可用");
        }
        return mapper;
    }

    /**
     * 获取版本发布 Mapper，版本记录必须真实落库形成可追溯发布记录。
     */
    private PilotReleaseVersionMapper requireVersionMapper() {
        PilotReleaseVersionMapper mapper = versionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("试点版本发布组件不可用");
        }
        return mapper;
    }

    /**
     * 获取租户版本状态 Mapper，用于维护每个试点租户的当前版本。
     */
    private PilotTenantVersionStateMapper requireStateMapper() {
        PilotTenantVersionStateMapper mapper = stateMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("试点租户版本状态组件不可用");
        }
        return mapper;
    }

    /**
     * 获取租户版本历史 Mapper，用于记录每次升级流水。
     */
    private PilotTenantVersionHistoryMapper requireHistoryMapper() {
        PilotTenantVersionHistoryMapper mapper = historyMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("试点租户版本历史组件不可用");
        }
        return mapper;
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
