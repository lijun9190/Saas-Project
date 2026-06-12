package com.aicode.saas;

import com.aicode.saas.config.MybatisPlusConfig;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.TenantLeadFormMapper;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.integration.mapper.ApiKeyMapper;
import com.aicode.saas.module.integration.mapper.ApiUsageLogMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.security.TenantSqlContext;
import com.aicode.saas.service.ExternalTenantStatusGuard;
import com.aicode.saas.service.OpenCrmApiService;
import com.aicode.saas.service.PlatformOrderQueryService;
import com.aicode.saas.service.PublicLeadCaptureService;
import com.aicode.saas.service.RuntimeModeGuard;
import com.aicode.saas.service.TenantLeadService;
import com.aicode.saas.service.TenantMemberService;
import com.aicode.saas.service.TenantSqlScopeExecutor;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 匿名入口租户拦截器集成测试，使用内存库覆盖真实 MyBatis-Plus 租户 SQL 改写链。
 */
class AnonymousEntryTenantInterceptorIntegrationTest {

    /**
     * 每个测试后清理线程上下文，避免测试线程复用污染后续租户断言。
     */
    @AfterEach
    void clearTenantContext() {
        TenantSqlContext.clear();
    }

    /**
     * 验证公开表单仅在精确首查时绕过，取得租户后线索写入受真实拦截器保护。
     */
    @Test
    void shouldBootstrapPublicFormAndInsertLeadWithinResolvedTenant() throws Exception {
        TestDatabase database = createDatabase();
        database.jdbc.update("INSERT INTO tenant (id, name, status) VALUES (88, '租户八十八', 'active')");
        database.jdbc.update("INSERT INTO crm_tenant_lead_form "
                + "(tenant_id, form_key, default_source, owner_strategy, status) "
                + "VALUES (88, 'form-h2-public', '官网表单', 'load', 'active')");

        try (SqlSession session = database.sessionFactory.openSession(true)) {
            TenantSqlScopeExecutor executor = new TenantSqlScopeExecutor();
            PublicLeadCaptureService service = new PublicLeadCaptureService(
                    provider(session.getMapper(TenantLeadFormMapper.class)),
                    provider(session.getMapper(LeadMapper.class)),
                    executor,
                    new ExternalTenantStatusGuard(provider(session.getMapper(TenantMapper.class))));

            Map<String, Object> result = service.submitPublicLead(
                    "form-h2-public", "198.51.100.8", map("name", "真实拦截链线索"));

            assertEquals(88L, result.get("tenantId"));
            assertEquals(1, database.jdbc.queryForObject(
                    "SELECT COUNT(*) FROM crm_lead WHERE tenant_id = 88", Integer.class));
            assertFalse(TenantSqlContext.hasTenant());
        }
    }

    /**
     * 验证 API Key 首查后，scope 迁移、限流、查询、写入和调用日志均绑定可信租户。
     */
    @Test
    void shouldScopeOpenApiMigrationLimitDataAndUsageToAuthenticatedTenant() throws Exception {
        TestDatabase database = createDatabase();
        database.jdbc.update("INSERT INTO tenant (id, name, status) VALUES (88, '租户八十八', 'active')");
        database.jdbc.update("INSERT INTO tenant (id, name, status) VALUES (99, '租户九十九', 'active')");
        database.jdbc.update("INSERT INTO crm_customer "
                + "(tenant_id, customer_no, name, contact_name, priority, public_pool_status, "
                + "public_pool_review_status, created_at, concurrency_version) "
                + "VALUES (88, 'C-88', '可见客户', '联系人甲', 'normal', 'public_pool', 'none', CURRENT_TIMESTAMP, 1)");
        database.jdbc.update("INSERT INTO crm_customer "
                + "(tenant_id, customer_no, name, contact_name, priority, public_pool_status, "
                + "public_pool_review_status, created_at, concurrency_version) "
                + "VALUES (99, 'C-99', '隔离客户', '联系人乙', 'normal', 'public_pool', 'none', CURRENT_TIMESTAMP, 1)");
        String readHash = OpenCrmApiService.hashKey("ak_h2_read");
        String writeHash = OpenCrmApiService.hashKey("ak_h2_write");
        database.jdbc.update("INSERT INTO integration_api_key "
                + "(tenant_id, key_name, key_hash, scope_config, key_status, created_by_user_id) "
                + "VALUES (88, '读取密钥', ?, 'customer:read', 'active', 10)", readHash);
        database.jdbc.update("INSERT INTO integration_api_key "
                + "(tenant_id, key_name, key_hash, scope_config, key_status, created_by_user_id) "
                + "VALUES (99, '写入密钥', ?, '[\"lead:write\"]', 'active', 11)", writeHash);

        try (SqlSession session = database.sessionFactory.openSession(true)) {
            OpenCrmApiService service = openApiService(session);

            List<Map<String, Object>> customers = service.query(
                    "ak_h2_read", "customer", Collections.emptyMap());
            Map<String, Object> lead = service.create(
                    "ak_h2_write", "lead", map("name", "租户九十九线索", "source", "open_api"));

            assertEquals(1, customers.size());
            assertEquals("可见客户", customers.get(0).get("name"));
            assertEquals(99L, lead.get("tenantId"));
            assertEquals("[\"customer:read\"]", database.jdbc.queryForObject(
                    "SELECT scope_config FROM integration_api_key WHERE key_hash = ?", String.class, readHash));
            assertEquals(1, database.jdbc.queryForObject(
                    "SELECT COUNT(*) FROM crm_lead WHERE tenant_id = 99", Integer.class));
            assertEquals(0, database.jdbc.queryForObject(
                    "SELECT COUNT(*) FROM crm_lead WHERE tenant_id = 88", Integer.class));
            assertEquals(2, database.jdbc.queryForObject(
                    "SELECT COUNT(*) FROM integration_api_usage_log", Integer.class));
            assertFalse(TenantSqlContext.hasTenant());
        }
    }

    /**
     * 验证真实模式空库通过实际 Mapper 和租户拦截器返回空结果，不回落到固定演示数据。
     */
    @Test
    void shouldReturnEmptyRealModeResultsThroughActualMappers() throws Exception {
        TestDatabase database = createDatabase();

        try (SqlSession session = database.sessionFactory.openSession(true)) {
            TenantMemberService memberService = new TenantMemberService(
                    provider(session.getMapper(TenantMemberMapper.class)),
                    provider(null), provider(null), provider(null));
            memberService.setRuntimeModeGuard(new RuntimeModeGuard(RuntimeModeGuard.REAL));
            TenantLeadService leadService = new TenantLeadService(provider(session.getMapper(LeadMapper.class)));
            leadService.setRuntimeModeGuard(new RuntimeModeGuard(RuntimeModeGuard.REAL));
            PlatformOrderQueryService orderService = new PlatformOrderQueryService(
                    provider(session.getMapper(OrderMapper.class)), provider(null), provider(null),
                    provider(null), provider(null), provider(null),
                    new ConsoleDisplayNameResolver(provider(null), provider(null)));
            orderService.setRuntimeModeGuard(new RuntimeModeGuard(RuntimeModeGuard.REAL));
            TenantSqlScopeExecutor executor = new TenantSqlScopeExecutor();

            assertEquals(Collections.emptyList(), executor.withTenant(88L, () -> memberService.tenantMembers(88L)));
            assertEquals(Collections.emptyList(), executor.withTenant(88L, () -> leadService.tenantLeads(88L)));
            assertEquals(Collections.emptyList(), executor.withBypass(
                    "default-gate-platform-order-empty-query",
                    (java.util.function.Supplier<List<Map<String, Object>>>) orderService::platformOrders));
        }
    }

    /**
     * 创建开放 API 服务并绑定同一真实 MyBatis 会话中的全部 Mapper。
     */
    private OpenCrmApiService openApiService(SqlSession session) {
        return new OpenCrmApiService(
                provider(session.getMapper(ApiKeyMapper.class)),
                provider(session.getMapper(CustomerMapper.class)),
                provider(session.getMapper(LeadMapper.class)),
                provider(session.getMapper(ApiUsageLogMapper.class)),
                new TenantSqlScopeExecutor(),
                new ExternalTenantStatusGuard(provider(session.getMapper(TenantMapper.class))));
    }

    /**
     * 创建隔离内存数据库和项目真实 MyBatis-Plus 插件链，不访问开发或生产数据库。
     */
    private TestDatabase createDatabase() throws Exception {
        String databaseName = "anonymous_entry_" + UUID.randomUUID().toString().replace("-", "");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + databaseName + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        createSchema(jdbc);

        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.addMapper(TenantMapper.class);
        configuration.addMapper(TenantLeadFormMapper.class);
        configuration.addMapper(LeadMapper.class);
        configuration.addMapper(CustomerMapper.class);
        configuration.addMapper(ApiKeyMapper.class);
        configuration.addMapper(ApiUsageLogMapper.class);
        configuration.addMapper(TenantMemberMapper.class);
        configuration.addMapper(OrderMapper.class);
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setConfiguration(configuration);
        factory.setPlugins(new MybatisPlusConfig().mybatisPlusInterceptor());
        return new TestDatabase(jdbc, factory.getObject());
    }

    /**
     * 创建匿名入口专项测试所需最小结构，字段与生产模型保持同名映射。
     */
    private void createSchema(JdbcTemplate jdbc) {
        jdbc.execute("CREATE TABLE tenant (id BIGINT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(128), "
                + "industry VARCHAR(64), company_size VARCHAR(64), contact_name VARCHAR(64), "
                + "contact_phone VARCHAR(64), contact_email VARCHAR(128), address VARCHAR(255), "
                + "status VARCHAR(32), status_reason VARCHAR(255), created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
        jdbc.execute("CREATE TABLE crm_tenant_lead_form (id BIGINT AUTO_INCREMENT PRIMARY KEY, "
                + "tenant_id BIGINT NOT NULL, form_key VARCHAR(128) NOT NULL UNIQUE, default_source VARCHAR(64), "
                + "owner_strategy VARCHAR(32), default_owner_user_id BIGINT, status VARCHAR(32), "
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
        jdbc.execute("CREATE TABLE crm_lead (id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT NOT NULL, "
                + "name VARCHAR(128), company VARCHAR(128), source VARCHAR(64), phone VARCHAR(64), "
                + "email VARCHAR(128), remark VARCHAR(500), channel VARCHAR(64), campaign VARCHAR(128), "
                + "campaign_id BIGINT, utm_source VARCHAR(128), utm_medium VARCHAR(128), utm_campaign VARCHAR(128), "
                + "utm_content VARCHAR(128), utm_term VARCHAR(128), queue_id BIGINT, queue_status VARCHAR(32), "
                + "owner_user_id BIGINT, status VARCHAR(32), nurture_stage VARCHAR(32), lead_score INT, "
                + "sla_deadline_at TIMESTAMP, first_response_at TIMESTAMP, invalid_reason VARCHAR(255), "
                + "assignment_review_status VARCHAR(32), assignment_reviewed_by_user_id BIGINT, "
                + "assignment_reviewed_at TIMESTAMP, assignment_review_remark VARCHAR(500), "
                + "converted_customer_id BIGINT, created_at TIMESTAMP, concurrency_version INT)");
        jdbc.execute("CREATE TABLE crm_customer (id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT NOT NULL, "
                + "customer_no VARCHAR(64), name VARCHAR(128), owner_user_id BIGINT, parent_customer_id BIGINT, "
                + "source_lead_id BIGINT, contact_name VARCHAR(64), priority VARCHAR(32), industry VARCHAR(64), "
                + "region VARCHAR(64), company_size VARCHAR(64), customer_type VARCHAR(32), lifecycle_stage VARCHAR(32), "
                + "source VARCHAR(64), address VARCHAR(255), longitude VARCHAR(64), latitude VARCHAR(64), "
                + "last_deal_at TIMESTAMP, health_status VARCHAR(32), public_pool_status VARCHAR(32), "
                + "public_pool_reason VARCHAR(255), public_pool_retain_until TIMESTAMP, public_pool_due_at TIMESTAMP, "
                + "public_pool_review_status VARCHAR(32), public_pool_reviewed_by_user_id BIGINT, "
                + "public_pool_reviewed_at TIMESTAMP, public_pool_review_remark VARCHAR(500), "
                + "created_at TIMESTAMP, concurrency_version INT)");
        jdbc.execute("CREATE TABLE integration_api_key (id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT NOT NULL, "
                + "key_name VARCHAR(128), key_hash VARCHAR(128) NOT NULL UNIQUE, scope_config VARCHAR(1000), "
                + "key_status VARCHAR(32), created_by_user_id BIGINT, last_used_at TIMESTAMP, "
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
        jdbc.execute("CREATE TABLE integration_api_usage_log (id BIGINT AUTO_INCREMENT PRIMARY KEY, "
                + "tenant_id BIGINT NOT NULL, api_key_id BIGINT NOT NULL, request_path VARCHAR(255), "
                + "status_code INT, duration_ms BIGINT, error_message VARCHAR(500), "
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
        jdbc.execute("CREATE TABLE tenant_member (id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT NOT NULL, "
                + "user_id BIGINT NOT NULL, role_code VARCHAR(32), department_id BIGINT, status VARCHAR(32), "
                + "joined_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
        jdbc.execute("CREATE TABLE billing_order (id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT NOT NULL, "
                + "order_no VARCHAR(64), plan_code VARCHAR(32), order_type VARCHAR(32), channel VARCHAR(32), "
                + "amount_cent INT, status VARCHAR(32), provider_trade_no VARCHAR(128), failure_reason VARCHAR(255), "
                + "handling_status VARCHAR(32), handling_note VARCHAR(255), handled_by BIGINT, handled_at TIMESTAMP, "
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, paid_at TIMESTAMP)");
    }

    /**
     * 把真实 Mapper 暴露为 ObjectProvider，复用生产服务的依赖装配边界。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    /**
     * 创建有序参数映射，保持测试请求体可读。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 匿名入口专项数据库句柄，统一持有数据源、JDBC 和 MyBatis 会话工厂。
     */
    private static class TestDatabase {
        private final JdbcTemplate jdbc;
        private final SqlSessionFactory sessionFactory;

        private TestDatabase(JdbcTemplate jdbc, SqlSessionFactory sessionFactory) {
            this.jdbc = jdbc;
            this.sessionFactory = sessionFactory;
        }
    }
}
