package com.aicode.saas.security;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;

/**
 * JWT 认证过滤器，从 Authorization 请求头中解析当前登录用户。
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtTokenService jwtTokenService;
    private final JwtTokenInvalidationService jwtTokenInvalidationService;

    /**
     * 注入 JWT 服务，用于每次请求解析 Bearer Token。
     */
    public JwtAuthenticationFilter(JwtTokenService jwtTokenService) {
        this(jwtTokenService, null);
    }

    /**
     * 注入 JWT 服务和失效登记服务，用于每次请求解析并拒绝已登出的 Bearer Token。
     */
    public JwtAuthenticationFilter(JwtTokenService jwtTokenService,
                                   JwtTokenInvalidationService jwtTokenInvalidationService) {
        this.jwtTokenService = jwtTokenService;
        this.jwtTokenInvalidationService = jwtTokenInvalidationService;
    }

    /**
     * 解析请求令牌并写入 SecurityContext，失败时让后续安全链返回未认证结果。
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (StringUtils.hasText(header) && header.startsWith("Bearer ")) {
            try {
                String token = header.substring(7);
                if (jwtTokenInvalidationService != null && jwtTokenInvalidationService.isInvalidated(token)) {
                    SecurityContextHolder.clearContext();
                    filterChain.doFilter(request, response);
                    return;
                }
                LoginUser user = jwtTokenService.parseToken(token);
                String authority = "platform".equals(user.getUserType()) ? "ROLE_PLATFORM" : "ROLE_TENANT";
                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                        user,
                        null,
                        Collections.singletonList(new SimpleGrantedAuthority(authority))
                );
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (RuntimeException ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }
}
