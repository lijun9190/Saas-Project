package com.aicode.saas.security;

import com.aicode.saas.module.system.mapper.UserAccountMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityConfigurerAdapter;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Spring Security 配置，定义登录放行、租户后台认证和平台后台角色边界。
 */
@Configuration
public class SecurityConfig extends WebSecurityConfigurerAdapter {
    private final JwtTokenService jwtTokenService;
    private final JwtTokenInvalidationService jwtTokenInvalidationService;
    private final UserAccountMapper userAccountMapper;
    @Value("${saas.security.cors.allowed-origin-patterns:http://localhost:*,http://127.0.0.1:*}")
    private String allowedOriginPatterns = "http://localhost:*,http://127.0.0.1:*";

    /**
     * 注入 JWT 服务和失效登记服务，用于注册认证过滤器。
     */
    public SecurityConfig(JwtTokenService jwtTokenService,
                          JwtTokenInvalidationService jwtTokenInvalidationService) {
        this(jwtTokenService, jwtTokenInvalidationService, null);
    }

    /**
     * 注入 JWT 服务、失效登记服务和用户 Mapper，用于注册会话版本校验过滤器。
     */
    @Autowired
    public SecurityConfig(JwtTokenService jwtTokenService,
                          JwtTokenInvalidationService jwtTokenInvalidationService,
                          UserAccountMapper userAccountMapper) {
        this.jwtTokenService = jwtTokenService;
        this.jwtTokenInvalidationService = jwtTokenInvalidationService;
        this.userAccountMapper = userAccountMapper;
    }

    /**
     * 配置无状态 API 安全策略，租户后台和平台后台都先在安全链校验各自角色边界。
     */
    @Override
    protected void configure(HttpSecurity http) throws Exception {
        http.cors()
                .and()
                .csrf().disable()
                .headers()
                // CSP 先按前后端分离 API 的最小来源收敛，降低 localStorage token 阶段的 XSS 放大风险。
                .contentSecurityPolicy("default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self' http://localhost:* http://127.0.0.1:*")
                .and()
                .and()
                .sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                .and()
                .authorizeRequests()
                .antMatchers("/api/auth/login", "/api/auth/register",
                        "/api/auth/password/forgot", "/api/auth/password/reset",
                        "/api/public/leads/**",
                        // 开放 CRM API 使用 X-API-Key 在业务层鉴权，这里只放行该命名前缀避免 JWT 提前截断。
                        "/open-api/crm/**").permitAll()
                .antMatchers("/api/auth/logout", "/api/auth/me").authenticated()
                .antMatchers("/api/platform/**").hasRole("PLATFORM")
                .antMatchers("/api/tenant/**").hasRole("TENANT")
                .anyRequest().authenticated()
                .and()
                .exceptionHandling()
                .authenticationEntryPoint((request, response, authException) -> response.sendError(401, "Unauthorized"))
                .accessDeniedHandler((request, response, accessDeniedException) -> response.sendError(403, "Forbidden"))
                .and()
                .addFilterBefore(new JwtAuthenticationFilter(jwtTokenService, jwtTokenInvalidationService,
                                userAccountMapper == null ? null : userAccountMapper::selectById),
                        UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(new TenantSqlContextFilter(), JwtAuthenticationFilter.class);
    }

    /**
     * 密码编码器，注册和登录均使用 BCrypt 保护密码。
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * 配置本地开发跨域，允许 Vue2 开发服务器访问 Spring Boot API。
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        // 生产环境必须通过配置显式收紧域名，本地默认值仅服务 Vue 开发端口切换。
        configuration.setAllowedOriginPatterns(parseAllowedOriginPatterns());
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(Collections.singletonList("*"));
        configuration.setExposedHeaders(Collections.singletonList("Authorization"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    /**
     * 解析跨域来源配置，过滤空白项，避免生产环境只能修改代码才能收紧 CORS。
     */
    private List<String> parseAllowedOriginPatterns() {
        return Arrays.stream(allowedOriginPatterns.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .collect(Collectors.toList());
    }
}
