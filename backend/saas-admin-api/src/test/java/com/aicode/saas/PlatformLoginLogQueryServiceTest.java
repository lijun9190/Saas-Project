package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.auth.model.LoginLog;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PlatformLoginLogQueryService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 平台登录日志查询服务测试，验证登录安全读模型已从控制台巨型服务中独立出来。
 */
class PlatformLoginLogQueryServiceTest {

    /**
     * 验证独立服务能读取真实登录日志、补齐展示名称并计算失败风险字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldQueryLoginLogsWithNamesAndRiskFieldsFromDedicatedService() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectById(99L)).thenReturn(new Tenant(99L, "真实企业"));
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "真实用户",
                "real-user@example.com", "[REDACTED]"));
        LoginLog loginLog = new LoginLog(99L, 10L, "r***@example.com", "tenant",
                "failed", "账号或密码错误", "10.0.0.8", "Mozilla/5.0");
        ReflectionTestUtils.setField(loginLog, "id", 800L);
        ReflectionTestUtils.setField(loginLog, "createdAt", LocalDateTime.of(2026, 5, 18, 10, 30));
        when(loginLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(loginLog));
        PlatformLoginLogQueryService service = new PlatformLoginLogQueryService(tenantMapperProvider,
                userAccountMapperProvider, auditLogMapperProvider, loginLogMapper);

        List<Map<String, Object>> logs = service.loginLogs("failed", "tenant", null, null, null);

        assertEquals(1, logs.size());
        Map<String, Object> first = logs.get(0);
        assertEquals(800L, first.get("id"));
        assertEquals("真实企业", first.get("tenantName"));
        assertEquals("真实用户", first.get("actor"));
        assertEquals("r***@example.com", first.get("loginAccount"));
        assertEquals("tenant", first.get("userType"));
        assertEquals("failed", first.get("loginResult"));
        assertEquals("medium", first.get("riskLevel"));
        assertEquals("中风险", first.get("riskLabel"));
        assertEquals("内网地址", first.get("loginRegion"));
        assertEquals("10.0.0.8", first.get("ipAddress"));
    }
}
