package com.aicode.saas.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 租户 SQL 请求过滤器，把可信登录身份传播到当前数据库执行线程并在请求结束后清理。
 */
public class TenantSqlContextFilter extends OncePerRequestFilter {

    /**
     * 租户请求绑定租户编号，平台请求进入有固定原因的显式绕过，匿名入口由业务服务自行建立作用域。
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        TenantSqlContext.clear();
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser)) {
                filterChain.doFilter(request, response);
                return;
            }
            LoginUser user = (LoginUser) authentication.getPrincipal();
            if ("platform".equals(user.getUserType())) {
                try (TenantSqlContext.Scope ignored = TenantSqlContext.openBypass("platform-request")) {
                    filterChain.doFilter(request, response);
                }
                return;
            }
            if (user.getTenantId() != null) {
                try (TenantSqlContext.Scope ignored = TenantSqlContext.openTenant(user.getTenantId())) {
                    filterChain.doFilter(request, response);
                }
                return;
            }
            filterChain.doFilter(request, response);
        } finally {
            // Servlet 线程会被容器复用，任何认证和异常分支都必须清除数据库租户状态。
            TenantSqlContext.clear();
        }
    }
}
