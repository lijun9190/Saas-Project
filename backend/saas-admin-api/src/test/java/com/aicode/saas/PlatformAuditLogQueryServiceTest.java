package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PlatformAuditLogQueryService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 平台审计日志查询服务测试，验证审计读模型从控制台巨型服务中独立出来。
 */
class PlatformAuditLogQueryServiceTest {

    /**
     * 验证独立服务能读取真实审计日志，并补齐租户和操作者的可读名称。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldQueryAuditLogsWithTenantAndActorNamesFromDedicatedService() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new AuditLog(301L, 88L, 10L, "auth.login", "用户登录成功")
        ));
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "真实用户",
                "real-user@example.com", "[REDACTED]"));
        PlatformAuditLogQueryService service = new PlatformAuditLogQueryService(tenantMapperProvider,
                userAccountMapperProvider, auditLogMapperProvider);

        List<Map<String, Object>> logs = service.auditLogs();

        assertEquals(1, logs.size());
        Map<String, Object> first = logs.get(0);
        assertEquals(301L, first.get("id"));
        assertEquals(88L, first.get("tenantId"));
        assertEquals("真实企业", first.get("tenantName"));
        assertEquals(10L, first.get("actorUserId"));
        assertEquals("真实用户", first.get("actor"));
        assertEquals("auth.login", first.get("action"));
        assertEquals("用户登录成功", first.get("detail"));
    }

    /**
     * 验证平台审计查询支持结构化筛选，并对详情中的联系方式做展示脱敏。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldQueryStructuredAuditLogsWithFiltersAndSanitizedDetail() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        AuditLog highRisk = new AuditLog(401L, 88L, 10L, "customer.merged",
                "合并客户，手机号=13812345678");
        highRisk.markObject("customer", 501L, "high");
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(highRisk));
        PlatformAuditLogQueryService service = new PlatformAuditLogQueryService(tenantMapperProvider,
                userAccountMapperProvider, auditLogMapperProvider);

        List<Map<String, Object>> logs = service.auditLogs(88L, "customer.merged",
                "customer", 501L, 10L, "2026-05-01", "2026-05-31");

        Map<String, Object> first = logs.get(0);
        assertEquals("customer", first.get("objectType"));
        assertEquals(501L, first.get("objectId"));
        assertEquals("high", first.get("riskLevel"));
        assertEquals("合并客户，手机号=138****5678", first.get("detail"));
    }
}
