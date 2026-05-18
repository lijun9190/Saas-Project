package com.aicode.saas;

import com.aicode.saas.config.MybatisPlusConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MyBatis-Plus 配置测试，验证真实数据库分页查询具备分页拦截器。
 */
class MybatisPlusConfigTest {

    /**
     * 验证分页插件已注册，避免 selectPage 在真实 MySQL 下退化为无分页查询。
     */
    @Test
    void shouldRegisterPaginationInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusConfig().mybatisPlusInterceptor();

        assertTrue(interceptor.getInterceptors().stream()
                .anyMatch(item -> item instanceof PaginationInnerInterceptor));
    }
}
