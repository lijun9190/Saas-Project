package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.tenant.mapper.PlatformTenantOpsNoteMapper;
import com.aicode.saas.module.tenant.mapper.PlatformTenantOpsTodoMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PlatformTenantOpsNote;
import com.aicode.saas.module.tenant.model.PlatformTenantOpsTodo;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.support.ConsoleAuditDetailSanitizer;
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
 * 平台租户运营备注服务，管理平台侧交付跟进备注、下一步跟进时间和内部待办队列。
 */
@Service
public class PlatformTenantOpsNoteService {
    private static final List<String> NOTE_TYPES = Arrays.asList("follow_up", "delivery_issue", "result");
    private static final List<String> TODO_FILTER_STATUSES = Arrays.asList("pending", "overdue", "completed", "canceled");

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PlatformTenantOpsNoteMapper> noteMapperProvider;
    private final ObjectProvider<PlatformTenantOpsTodoMapper> todoMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入平台运营备注服务依赖，所有读写都先校验平台租户管理权限。
     */
    @Autowired
    public PlatformTenantOpsNoteService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                        ObjectProvider<PlatformTenantOpsNoteMapper> noteMapperProvider,
                                        ObjectProvider<PlatformTenantOpsTodoMapper> todoMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                        RbacPermissionService rbacPermissionService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.noteMapperProvider = noteMapperProvider;
        this.todoMapperProvider = todoMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 新增平台运营备注，并在存在下一步跟进时间时生成平台内部待办。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createOpsNote(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                             Long tenantId, Map<String, Object> body) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        String noteType = normalizeNoteType(optionalString(firstPresent(body, "noteType", "type")));
        String content = safeRequiredText(firstPresent(body, "content", "note"), "运营备注内容不能为空");
        String issue = safeOptionalText(firstPresent(body, "issue", "problem"));
        String result = safeOptionalText(firstPresent(body, "result", "handlingResult"));
        LocalDateTime nextFollowAt = parseOptionalTime(firstPresent(body, "nextFollowAt", "nextFollowTime"));
        PlatformTenantOpsNote note = new PlatformTenantOpsNote(null, tenant.getId(), noteType, content, issue,
                result, nextFollowAt, actorUserId);
        requireNoteMapper().insert(note);
        PlatformTenantOpsTodo todo = nextFollowAt == null ? null : syncTodoForNote(actorUserId, note);
        writeTenantAudit(tenant.getId(), actorUserId, "tenant.ops_note_created",
                "平台租户 " + tenant.getId() + " 新增运营备注，noteId=" + note.getId()
                        + "，nextFollowAt=" + timeText(nextFollowAt) + "，internalOnly=true");
        return noteRow(note, todo);
    }

    /**
     * 查询平台运营备注列表，默认过滤软删除备注，返回字段不包含租户 CRM 客户备注信息。
     */
    public List<Map<String, Object>> opsNotes(String actorRoleScope, String actorRoleCode, Long tenantId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        List<PlatformTenantOpsNote> notes = requireNoteMapper().selectList(new QueryWrapper<PlatformTenantOpsNote>()
                .eq("tenant_id", tenant.getId())
                .eq("deleted", 0)
                .orderByDesc("created_at")
                .last("limit 200"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (notes == null) {
            return rows;
        }
        for (PlatformTenantOpsNote note : notes) {
            if (!note.isDeleted()) {
                rows.add(noteRow(note, null));
            }
        }
        return rows;
    }

    /**
     * 软删除平台运营备注，保留原始记录并取消关联的待完成待办。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> deleteOpsNote(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                             Long tenantId, Long noteId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        PlatformTenantOpsNote note = requireActiveNote(tenant.getId(), noteId);
        LocalDateTime now = LocalDateTime.now();
        note.markDeleted(actorUserId, now);
        requireNoteMapper().updateById(note);
        PlatformTenantOpsTodo todo = todoByNoteId(tenant.getId(), note.getId());
        if (todo != null && "pending".equals(todo.getStatus())) {
            todo.cancel(actorUserId, now);
            requireTodoMapper().updateById(todo);
        }
        writeTenantAudit(tenant.getId(), actorUserId, "tenant.ops_note_deleted",
                "平台租户 " + tenant.getId() + " 删除运营备注，noteId=" + note.getId() + "，internalOnly=true");
        return row("tenantId", tenant.getId(), "noteId", note.getId(), "deleted", true, "deletedAt", note.getDeletedAt());
    }

    /**
     * 更新平台运营备注的下一步跟进时间，并同步同一备注的既有待办，避免重复生成待办。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateNextFollowAt(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                                  Long tenantId, Long noteId, Map<String, Object> body) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        PlatformTenantOpsNote note = requireActiveNote(tenant.getId(), noteId);
        LocalDateTime nextFollowAt = parseRequiredTime(firstPresent(body, "nextFollowAt", "nextFollowTime"),
                "下一步跟进时间不能为空");
        note.updateNextFollowAt(nextFollowAt, LocalDateTime.now());
        requireNoteMapper().updateById(note);
        PlatformTenantOpsTodo todo = syncTodoForNote(actorUserId, note);
        writeTenantAudit(tenant.getId(), actorUserId, "tenant.ops_note_follow_time_updated",
                "平台租户 " + tenant.getId() + " 更新运营备注跟进时间，noteId=" + note.getId()
                        + "，nextFollowAt=" + nextFollowAt + "，internalOnly=true");
        return noteRow(note, todo);
    }

    /**
     * 查询平台运营待办，支持 pending、overdue、completed 和 canceled 状态筛选。
     */
    public List<Map<String, Object>> opsTodos(String actorRoleScope, String actorRoleCode, Long tenantId,
                                              String status, LocalDateTime now) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        String normalizedStatus = normalizeTodoStatus(status);
        LocalDateTime currentTime = now == null ? LocalDateTime.now() : now;
        List<PlatformTenantOpsTodo> todos = requireTodoMapper().selectList(new QueryWrapper<PlatformTenantOpsTodo>()
                .eq("tenant_id", tenant.getId())
                .orderByAsc("due_at")
                .last("limit 500"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (todos == null) {
            return rows;
        }
        for (PlatformTenantOpsTodo todo : todos) {
            String effectiveStatus = effectiveTodoStatus(todo, currentTime);
            if (normalizedStatus == null || normalizedStatus.equals(effectiveStatus)) {
                rows.add(todoRow(todo, effectiveStatus));
            }
        }
        return rows;
    }

    /**
     * 标记平台运营待办完成，完成动作只影响平台后台待办队列。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> completeTodo(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                            Long tenantId, Long todoId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        PlatformTenantOpsTodo todo = requireTodo(tenant.getId(), todoId);
        todo.complete(actorUserId, LocalDateTime.now());
        requireTodoMapper().updateById(todo);
        writeTenantAudit(tenant.getId(), actorUserId, "tenant.ops_todo_completed",
                "平台租户 " + tenant.getId() + " 完成运营待办，todoId=" + todo.getId() + "，internalOnly=true");
        return todoRow(todo, "completed");
    }

    /**
     * 取消平台运营待办，取消动作只影响平台后台筛选展示。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> cancelTodo(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                          Long tenantId, Long todoId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        PlatformTenantOpsTodo todo = requireTodo(tenant.getId(), todoId);
        todo.cancel(actorUserId, LocalDateTime.now());
        requireTodoMapper().updateById(todo);
        writeTenantAudit(tenant.getId(), actorUserId, "tenant.ops_todo_canceled",
                "平台租户 " + tenant.getId() + " 取消运营待办，todoId=" + todo.getId() + "，internalOnly=true");
        return todoRow(todo, "canceled");
    }

    /**
     * 根据备注同步平台待办，已存在同 noteId 待办时更新截止时间而不是重复插入。
     */
    private PlatformTenantOpsTodo syncTodoForNote(Long actorUserId, PlatformTenantOpsNote note) {
        if (note.getNextFollowAt() == null) {
            return null;
        }
        if (note.getId() == null) {
            throw new IllegalStateException("运营备注ID未回填");
        }
        PlatformTenantOpsTodo todo = todoByNoteId(note.getTenantId(), note.getId());
        if (todo == null) {
            todo = new PlatformTenantOpsTodo(null, note.getTenantId(), note.getId(), actorUserId,
                    "跟进租户运营备注", note.getContent(), note.getNextFollowAt());
            requireTodoMapper().insert(todo);
            writeTenantAudit(note.getTenantId(), actorUserId, "tenant.ops_todo_created",
                    "平台租户 " + note.getTenantId() + " 生成运营待办，noteId=" + note.getId()
                            + "，dueAt=" + note.getNextFollowAt() + "，internalOnly=true");
            return todo;
        }
        todo.reschedule(note.getNextFollowAt(), note.getContent(), LocalDateTime.now());
        requireTodoMapper().updateById(todo);
        writeTenantAudit(note.getTenantId(), actorUserId, "tenant.ops_todo_rescheduled",
                "平台租户 " + note.getTenantId() + " 同步运营待办时间，noteId=" + note.getId()
                        + "，dueAt=" + note.getNextFollowAt() + "，internalOnly=true");
        return todo;
    }

    /**
     * 校验调用者必须来自平台后台，并具备平台租户管理权限。
     */
    private void requirePlatformTenantManagePermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("当前角色无权访问平台运营备注");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), "platform.tenant.manage");
    }

    /**
     * 查询并校验目标租户存在，平台运营备注必须绑定真实租户。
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
     * 查询活跃平台运营备注，软删除备注不可再次更新或删除。
     */
    private PlatformTenantOpsNote requireActiveNote(Long tenantId, Long noteId) {
        if (noteId == null) {
            throw new IllegalArgumentException("运营备注ID不能为空");
        }
        PlatformTenantOpsNote note = requireNoteMapper().selectOne(new QueryWrapper<PlatformTenantOpsNote>()
                .eq("tenant_id", tenantId)
                .eq("id", noteId)
                .eq("deleted", 0));
        if (note == null || note.isDeleted()) {
            throw new IllegalArgumentException("运营备注不存在或已删除");
        }
        return note;
    }

    /**
     * 查询待办，待办必须属于当前平台运营租户上下文。
     */
    private PlatformTenantOpsTodo requireTodo(Long tenantId, Long todoId) {
        if (todoId == null) {
            throw new IllegalArgumentException("运营待办ID不能为空");
        }
        PlatformTenantOpsTodo todo = requireTodoMapper().selectOne(new QueryWrapper<PlatformTenantOpsTodo>()
                .eq("tenant_id", tenantId)
                .eq("id", todoId));
        if (todo == null) {
            throw new IllegalArgumentException("运营待办不存在");
        }
        return todo;
    }

    /**
     * 查询备注关联待办，用 noteId 唯一约束避免重复生成平台待办。
     */
    private PlatformTenantOpsTodo todoByNoteId(Long tenantId, Long noteId) {
        if (noteId == null) {
            return null;
        }
        return requireTodoMapper().selectOne(new QueryWrapper<PlatformTenantOpsTodo>()
                .eq("tenant_id", tenantId)
                .eq("note_id", noteId)
                .last("limit 1"));
    }

    /**
     * 标准化备注类型，避免任意文本污染平台运营备注分类。
     */
    private String normalizeNoteType(String value) {
        String noteType = value == null ? "follow_up" : value;
        if (NOTE_TYPES.contains(noteType)) {
            return noteType;
        }
        throw new IllegalArgumentException("运营备注类型不支持");
    }

    /**
     * 标准化待办筛选状态，空值表示不过滤。
     */
    private String normalizeTodoStatus(String value) {
        String status = optionalString(value);
        if (status == null || "all".equals(status)) {
            return null;
        }
        if (TODO_FILTER_STATUSES.contains(status)) {
            return status;
        }
        throw new IllegalArgumentException("运营待办状态不支持");
    }

    /**
     * 计算待办展示状态，逾期由平台后台按当前时间派生，不写回数据库。
     */
    private String effectiveTodoStatus(PlatformTenantOpsTodo todo, LocalDateTime now) {
        if ("completed".equals(todo.getStatus()) || "canceled".equals(todo.getStatus())) {
            return todo.getStatus();
        }
        if (todo.getDueAt() != null && todo.getDueAt().isBefore(now)) {
            return "overdue";
        }
        return "pending";
    }

    /**
     * 读取必填安全文本，命中凭据关键词时拒绝落库。
     */
    private String safeRequiredText(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        rejectSensitiveCredential(text);
        return text;
    }

    /**
     * 读取可选安全文本，命中凭据关键词时拒绝落库。
     */
    private String safeOptionalText(Object value) {
        String text = optionalString(value);
        if (text != null) {
            rejectSensitiveCredential(text);
        }
        return text;
    }

    /**
     * 拒绝保存可能包含密码、Token、密钥或外部凭据的运营备注字段。
     */
    private void rejectSensitiveCredential(String text) {
        if (ConsoleAuditDetailSanitizer.containsSensitiveCredential(text)) {
            throw new IllegalArgumentException("运营备注不得包含密码、Token、密钥或外部凭据");
        }
    }

    /**
     * 读取可选跟进时间，空值表示本条备注暂不生成待办。
     */
    private LocalDateTime parseOptionalTime(Object value) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        return parseRequiredTime(text, "下一步跟进时间格式不正确");
    }

    /**
     * 读取必填跟进时间，格式使用 ISO LocalDateTime 便于前后端和测试稳定传递。
     */
    private LocalDateTime parseRequiredTime(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        try {
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("下一步跟进时间格式不正确");
        }
    }

    /**
     * 按字段顺序读取第一个存在的请求值，用于兼容页面不同字段命名。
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
     * 写入平台运营审计，审计详情不包含备注正文和企业名称。
     */
    private void writeTenantAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = requireAuditLogMapper();
        AuditLog audit = new AuditLog(null, tenantId, actorUserId, action,
                ConsoleAuditDetailSanitizer.sanitize(detail));
        audit.markObject("platform_tenant_ops", tenantId, "normal");
        auditLogMapper.insert(audit);
    }

    /**
     * 将运营备注转换为接口字段，限定为平台运营域信息。
     */
    private Map<String, Object> noteRow(PlatformTenantOpsNote note, PlatformTenantOpsTodo todo) {
        Map<String, Object> row = row(
                "noteId", note.getId(),
                "tenantId", note.getTenantId(),
                "noteType", note.getNoteType(),
                "content", note.getContent(),
                "issue", note.getIssue(),
                "result", note.getResult(),
                "nextFollowAt", note.getNextFollowAt(),
                "createdByUserId", note.getCreatedByUserId(),
                "deleted", note.isDeleted(),
                "createdAt", note.getCreatedAt(),
                "updatedAt", note.getUpdatedAt()
        );
        if (todo != null) {
            row.put("todo", todoRow(todo, effectiveTodoStatus(todo, LocalDateTime.now())));
        }
        return row;
    }

    /**
     * 将运营待办转换为接口字段，逾期状态使用 effective status 展示。
     */
    private Map<String, Object> todoRow(PlatformTenantOpsTodo todo, String effectiveStatus) {
        return row(
                "todoId", todo.getId(),
                "tenantId", todo.getTenantId(),
                "noteId", todo.getNoteId(),
                "ownerUserId", todo.getOwnerUserId(),
                "title", todo.getTitle(),
                "content", todo.getContent(),
                "dueAt", todo.getDueAt(),
                "status", effectiveStatus,
                "storedStatus", todo.getStatus(),
                "completedByUserId", todo.getCompletedByUserId(),
                "canceledByUserId", todo.getCanceledByUserId(),
                "completedAt", todo.getCompletedAt(),
                "canceledAt", todo.getCanceledAt(),
                "createdAt", todo.getCreatedAt(),
                "updatedAt", todo.getUpdatedAt()
        );
    }

    private String timeText(LocalDateTime time) {
        return time == null ? "未设置" : String.valueOf(time);
    }

    private TenantMapper requireTenantMapper() {
        TenantMapper mapper = tenantMapperProvider == null ? null : tenantMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户组件不可用");
        }
        return mapper;
    }

    private PlatformTenantOpsNoteMapper requireNoteMapper() {
        PlatformTenantOpsNoteMapper mapper = noteMapperProvider == null ? null : noteMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("平台运营备注组件不可用");
        }
        return mapper;
    }

    private PlatformTenantOpsTodoMapper requireTodoMapper() {
        PlatformTenantOpsTodoMapper mapper = todoMapperProvider == null ? null : todoMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("平台运营待办组件不可用");
        }
        return mapper;
    }

    private AuditLogMapper requireAuditLogMapper() {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("平台审计组件不可用");
        }
        return mapper;
    }

    /**
     * 构造保持插入顺序的返回行，便于前端和测试稳定读取字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
