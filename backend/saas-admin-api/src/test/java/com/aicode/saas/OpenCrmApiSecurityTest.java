package com.aicode.saas;

import com.aicode.saas.api.OpenCrmApiController;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.security.JwtTokenInvalidationService;
import com.aicode.saas.security.JwtTokenService;
import com.aicode.saas.security.PlatformPermissionGuard;
import com.aicode.saas.security.SecurityConfig;
import com.aicode.saas.service.OpenCrmApiService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Open CRM 安全链测试，验证开放 API 使用 API Key 鉴权且不放宽后台 JWT 边界。
 */
@WebMvcTest(OpenCrmApiController.class)
@Import(SecurityConfig.class)
class OpenCrmApiSecurityTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private OpenCrmApiService openCrmApiService;
    @MockBean
    private JwtTokenService jwtTokenService;
    @MockBean
    private JwtTokenInvalidationService jwtTokenInvalidationService;
    @MockBean
    private UserAccountMapper userAccountMapper;
    @MockBean
    private PlatformPermissionGuard platformPermissionGuard;

    /**
     * 验证开放 CRM API 只携带 API Key 时能进入业务层，不应先被 JWT 安全链拦截。
     */
    @Test
    void shouldAllowOpenCrmApiKeyWithoutJwt() throws Exception {
        when(openCrmApiService.query(eq("ak_read"), eq("customer"), anyMap()))
                .thenReturn(Collections.emptyList());

        mockMvc.perform(get("/open-api/crm/customer").header("X-API-Key", "ak_read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    /**
     * 验证开放 CRM API 的无效 API Key 由业务层返回明确错误，而不是被 JWT entry point 截断。
     */
    @Test
    void shouldReturnBusinessErrorForInvalidOpenApiKey() throws Exception {
        when(openCrmApiService.query(eq("ak_invalid"), eq("customer"), anyMap()))
                .thenThrow(new IllegalArgumentException("API Key 无效"));

        mockMvc.perform(get("/open-api/crm/customer").header("X-API-Key", "ak_invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("API Key 无效"));
    }

    /**
     * 验证平台和租户后台仍然必须携带 JWT，开放 API 放行不能扩大后台匿名访问面。
     */
    @Test
    void shouldKeepBackOfficeApisAuthenticated() throws Exception {
        mockMvc.perform(get("/api/platform/dashboard"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/tenant/dashboard"))
                .andExpect(status().isUnauthorized());
    }
}
