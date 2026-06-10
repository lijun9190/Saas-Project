package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.CrmDataQualityTaskMapper;
import com.aicode.saas.module.crm.model.CrmDataQualityTask;
import com.aicode.saas.service.TenantDataQualityTaskService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 数据质量治理任务服务测试，验证统一任务查询、受控处理和安全合并预览。
 */
class TenantDataQualityTaskServiceTest {

    /**
     * 验证治理任务列表按租户、负责人和状态收敛，并脱敏错误摘要。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListTasksWithinTenantOwnerAndSanitizeSummary() {
        CrmDataQualityTaskMapper taskMapper = mock(CrmDataQualityTaskMapper.class);
        when(taskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                task(1L, 88L, "customer", 501L, 20L, "pending",
                        "缺失字段 storageKey=C:\\secret\\raw.csv"),
                task(2L, 88L, "customer", 502L, 21L, "pending", "他人任务"),
                task(3L, 99L, "customer", 503L, 20L, "pending", "外部租户")
        ));
        TenantDataQualityTaskService service = service(taskMapper, mock(AuditLogMapper.class));

        List<Map<String, Object>> rows = service.tasks(88L, 20L, "member", map("status", "pending"));

        assertEquals(1, rows.size());
        assertEquals(501L, rows.get(0).get("objectId"));
        assertFalse(String.valueOf(rows.get(0).get("issueSummary")).contains("storageKey"));
        assertFalse(String.valueOf(rows.get(0).get("issueSummary")).contains("C:\\"));
    }

    /**
     * 验证标记处理、忽略和分配负责人只更新当前租户任务并写审计。
     */
    @Test
    void shouldHandleControlledActionsWithAudit() {
        CrmDataQualityTaskMapper taskMapper = mock(CrmDataQualityTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(taskMapper.selectOne(any(QueryWrapper.class))).thenReturn(task(1L, 88L, "customer", 501L, 20L,
                "pending", "缺联系人"));
        when(taskMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        TenantDataQualityTaskService service = service(taskMapper, auditLogMapper);

        Map<String, Object> resolved = service.handleTask(88L, 20L, "tenant_admin", 1L,
                map("action", "resolve", "remark", "已补齐"));
        Map<String, Object> ignored = service.handleTask(88L, 20L, "tenant_admin", 1L,
                map("action", "ignore", "remark", "确认无需处理"));
        Map<String, Object> assigned = service.handleTask(88L, 20L, "tenant_admin", 1L,
                map("action", "assign_owner", "targetOwnerUserId", 30L, "remark", "转交客户负责人"));

        assertEquals("resolved", resolved.get("status"));
        assertEquals("ignored", ignored.get("status"));
        assertEquals(30L, assigned.get("ownerUserId"));
        verify(auditLogMapper, org.mockito.Mockito.times(3)).insert(any());
    }

    /**
     * 验证安全合并只返回预览，不执行删除或更新。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewMergeWithoutDestructiveAction() {
        CrmDataQualityTaskMapper taskMapper = mock(CrmDataQualityTaskMapper.class);
        when(taskMapper.selectOne(any(QueryWrapper.class))).thenReturn(task(1L, 88L, "customer", 501L, 20L,
                "pending", "重复客户"));
        TenantDataQualityTaskService service = service(taskMapper, mock(AuditLogMapper.class));

        Map<String, Object> preview = service.mergePreview(88L, 20L, "tenant_admin", 1L,
                Arrays.asList(501L, 502L), 501L);

        assertEquals(true, preview.get("previewOnly"));
        assertEquals(false, preview.get("autoMerged"));
        assertEquals(2, ((List<?>) preview.get("candidateObjectIds")).size());
        verify(taskMapper, never()).delete(any(QueryWrapper.class));
        verify(taskMapper, never()).update(isNull(), any(UpdateWrapper.class));
    }

    /**
     * 验证普通成员不能处理他人治理任务。
     */
    @Test
    void shouldRejectMemberHandlingOtherOwnerTask() {
        CrmDataQualityTaskMapper taskMapper = mock(CrmDataQualityTaskMapper.class);
        when(taskMapper.selectOne(any(QueryWrapper.class))).thenReturn(task(1L, 88L, "customer", 501L, 30L,
                "pending", "他人任务"));
        TenantDataQualityTaskService service = service(taskMapper, mock(AuditLogMapper.class));

        assertThrows(IllegalArgumentException.class, () -> service.handleTask(88L, 20L, "member", 1L,
                map("action", "resolve", "remark", "越权")));
    }

    private TenantDataQualityTaskService service(CrmDataQualityTaskMapper taskMapper, AuditLogMapper auditLogMapper) {
        return new TenantDataQualityTaskService(provider(taskMapper), provider(auditLogMapper));
    }

    private CrmDataQualityTask task(Long id, Long tenantId, String objectType, Long objectId,
                                    Long ownerUserId, String status, String summary) {
        return new CrmDataQualityTask(id, tenantId, "missing_field:" + objectType + ":" + objectId,
                "missing_field", "缺失字段", objectType, objectId, ownerUserId,
                "customerName", summary, "补齐资料", status, "manual_scan", null, null, 10L);
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
