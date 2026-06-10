package com.aicode.saas;

import com.aicode.saas.config.MybatisPlusConfig;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.security.TenantSqlContext;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 真实 MySQL 租户拦截器集成测试，验证漏写租户条件时仍由框架阻断跨租户读写。
 */
class RealMysqlTenantInterceptorIsolationIntegrationTest {

    /**
     * 在创建数据源前校验真实 MySQL 测试已显式启用且目标库符合测试库约束。
     */
    @BeforeAll
    static void requireExplicitTestDatabase() {
        RealMysqlIntegrationSupport.requireExplicitTestDatabase();
    }

    /**
     * 每个测试后清理线程租户上下文，防止同一测试线程相互污染。
     */
    @AfterEach
    void clearTenantContext() {
        TenantSqlContext.clear();
    }

    /**
     * 验证查询、按编号读取和条件批量更新会自动追加租户条件，平台显式绕过仍可跨租户运营。
     */
    @Test
    void shouldEnforceTenantBoundaryAndAllowExplicitPlatformBypass() throws Exception {
        RealMysqlIntegrationSupport.initializeMissingSchema();
        long tenantOne = uniqueTenantId();
        long tenantTwo = tenantOne + 1L;
        String marker = UUID.randomUUID().toString().replace("-", "");
        long customerOne = insertCustomer(tenantOne, "拦截器租户一-" + marker);
        long customerTwo = insertCustomer(tenantTwo, "拦截器租户二-" + marker);
        SqlSessionFactory sessionFactory = createSessionFactory();

        try (SqlSession session = sessionFactory.openSession(true)) {
            CustomerMapper mapper = session.getMapper(CustomerMapper.class);
            try (TenantSqlContext.Scope ignored = TenantSqlContext.openTenant(tenantOne)) {
                List<Customer> visible = mapper.selectList(new QueryWrapper<Customer>()
                        .in("id", customerOne, customerTwo));
                assertEquals(1, visible.size());
                assertEquals(customerOne, visible.get(0).getId());
                assertNull(mapper.selectById(customerTwo));

                int crossTenantUpdates = mapper.update(null, new UpdateWrapper<Customer>()
                        .in("id", customerOne, customerTwo)
                        .set("priority", "high"));
                assertEquals(1, crossTenantUpdates);
            }

            try (TenantSqlContext.Scope ignored = TenantSqlContext.openBypass("mysql-platform-regression")) {
                List<Customer> visible = mapper.selectList(new QueryWrapper<Customer>()
                        .in("id", customerOne, customerTwo));
                assertEquals(2, visible.size());
                assertTrue(visible.stream().anyMatch(customer -> customerTwo == customer.getId()));
            }

            assertThrows(IllegalStateException.class,
                    () -> mapper.selectList(new QueryWrapper<Customer>().eq("id", customerOne)));
        }

        assertEquals("high", selectPriority(customerOne));
        assertEquals("normal", selectPriority(customerTwo));
    }

    /**
     * 使用项目真实 MyBatis-Plus 配置创建会话工厂，确保测试覆盖实际拦截器链而非手写 SQL。
     */
    private SqlSessionFactory createSessionFactory() throws Exception {
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.addMapper(CustomerMapper.class);
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(RealMysqlIntegrationSupport.dataSource());
        factory.setConfiguration(configuration);
        factory.setPlugins(new MybatisPlusConfig().mybatisPlusInterceptor());
        return factory.getObject();
    }

    /**
     * 插入两个不同租户的测试客户，测试数据使用唯一租户编号避免影响已有记录。
     */
    private long insertCustomer(long tenantId, String name) throws Exception {
        try (Connection connection = RealMysqlIntegrationSupport.openConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO crm_customer (tenant_id, customer_no, name, priority) VALUES (?, ?, ?, 'normal')",
                     Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, tenantId);
            statement.setString(2, "R6-" + UUID.randomUUID().toString().replace("-", ""));
            statement.setString(3, name);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new IllegalStateException("真实 MySQL 未返回客户主键");
                }
                return keys.getLong(1);
            }
        }
    }

    /**
     * 读取指定客户的优先级，验证跨租户批量更新只修改当前租户记录。
     */
    private String selectPriority(long customerId) throws Exception {
        try (Connection connection = RealMysqlIntegrationSupport.openConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT priority FROM crm_customer WHERE id = ?")) {
            statement.setLong(1, customerId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new IllegalStateException("真实 MySQL 客户记录不存在");
                }
                return resultSet.getString(1);
            }
        }
    }

    /**
     * 生成足够分散的正租户编号，避免并行真实库测试发生数据碰撞。
     */
    private long uniqueTenantId() {
        return 900000000L + Math.abs(System.nanoTime() % 90000000L);
    }
}
