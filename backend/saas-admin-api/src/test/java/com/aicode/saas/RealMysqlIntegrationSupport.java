package com.aicode.saas;

import org.junit.jupiter.api.Assumptions;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 真实 MySQL 集成测试支持工具，统一处理显式启用、安全库名校验和 application-prod.yml 配置读取。
 */
final class RealMysqlIntegrationSupport {
    private static final String ENABLED_PROPERTY = "saas.mysql.integration.enabled";
    private static final String URL_PROPERTY = "saas.mysql.integration.url";
    private static final String USER_PROPERTY = "saas.mysql.integration.user";
    private static final String PASSWORD_PROPERTY = "saas.mysql.integration.password";
    private static final String ALLOW_DEFAULT_DATABASE_PROPERTY = "saas.mysql.integration.allow-default-database";

    private RealMysqlIntegrationSupport() {
    }

    /**
     * 校验真实 MySQL 测试已显式启用，并限制连接到测试库或用户确认过的默认测试库。
     */
    static void requireExplicitTestDatabase() {
        Assumptions.assumeTrue(Boolean.parseBoolean(System.getProperty(ENABLED_PROPERTY)),
                "真实 MySQL 集成测试默认跳过，请显式设置 -D" + ENABLED_PROPERTY + "=true");
        String url = requiredProperty(URL_PROPERTY);
        String lowerUrl = url.toLowerCase(Locale.ROOT);
        boolean explicitlyAllowedDefaultDatabase = Boolean.parseBoolean(System.getProperty(ALLOW_DEFAULT_DATABASE_PROPERTY));
        Assumptions.assumeTrue(lowerUrl.contains("test") || lowerUrl.contains("integration") || explicitlyAllowedDefaultDatabase,
                "真实 MySQL 集成测试只允许连接测试库；如 application-prod.yml 已确认是测试库，请显式设置 -D"
                        + ALLOW_DEFAULT_DATABASE_PROPERTY + "=true");
        Assumptions.assumeFalse(lowerUrl.matches(".*[/]saas_project([?].*)?$") && !explicitlyAllowedDefaultDatabase,
                "真实 MySQL 集成测试不能直接连接默认业务库 saas_project，除非显式确认该库为测试库");
    }

    /**
     * 打开真实测试库连接，凭据优先来自 JVM 参数，缺省时从 application-prod.yml 读取，不输出明文敏感值。
     */
    static Connection openConnection() throws SQLException {
        return DriverManager.getConnection(requiredProperty(URL_PROPERTY),
                requiredProperty(USER_PROPERTY),
                requiredProperty(PASSWORD_PROPERTY));
    }

    /**
     * 创建供 MyBatis 集成测试使用的数据源，连接参数沿用同一显式测试库安全校验。
     */
    static DataSource dataSource() {
        return new DriverManagerDataSource(requiredProperty(URL_PROPERTY),
                requiredProperty(USER_PROPERTY),
                requiredProperty(PASSWORD_PROPERTY));
    }

    /**
     * 根据项目建表脚本只创建缺失表，不删除、清空或覆盖真实测试库中的已有数据。
     */
    static void initializeMissingSchema() throws Exception {
        String schema = readClasspathResource("db/schema.sql");
        if (schema == null) {
            throw new IllegalStateException("缺少数据库建表脚本");
        }
        try (Connection connection = openConnection()) {
            for (String statement : createTableStatements(schema)) {
                String tableName = tableName(statement);
                if (tableName != null && !tableExists(connection, tableName)) {
                    try (Statement sql = connection.createStatement()) {
                        sql.execute(statement);
                    }
                }
            }
        }
    }

    /**
     * 从建表脚本提取 CREATE TABLE 语句，忽略建库、选库和其他非建表内容。
     */
    private static List<String> createTableStatements(String schema) {
        List<String> statements = new ArrayList<>();
        for (String rawStatement : schema.split(";")) {
            String statement = rawStatement.replaceAll("(?m)^\\s*--.*$", "").trim();
            if (statement.toUpperCase(Locale.ROOT).startsWith("CREATE TABLE ")) {
                statements.add(statement);
            }
        }
        return statements;
    }

    /**
     * 从标准 CREATE TABLE 语句中读取表名，用于创建前检查。
     */
    private static String tableName(String statement) {
        String[] parts = statement.split("\\s+");
        return parts.length >= 3 ? parts[2].replace("`", "") : null;
    }

    /**
     * 检查目标表是否已经存在，避免建表脚本覆盖测试库现有结构和数据。
     */
    private static boolean tableExists(Connection connection, String tableName) throws SQLException {
        try (ResultSet tables = connection.getMetaData().getTables(
                connection.getCatalog(), null, tableName, new String[]{"TABLE"})) {
            return tables.next();
        }
    }

    /**
     * 读取必填测试配置，支持 application-prod.yml 和常见 ${ENV:default} 占位符。
     */
    private static String requiredProperty(String key) {
        String value = System.getProperty(key);
        if (value == null || value.trim().isEmpty()) {
            value = applicationDatasourceProperty(key);
        }
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException("缺少必填测试参数：" + key);
        }
        return resolveSpringPlaceholder(value.trim());
    }

    /**
     * 从 application-prod.yml 读取 datasource 配置，避免 Maven 命令行携带数据库密码。
     */
    private static String applicationDatasourceProperty(String key) {
        String yaml;
        try {
            yaml = readClasspathResource("application-prod.yml");
        } catch (Exception ex) {
            return null;
        }
        String yamlKey;
        if (URL_PROPERTY.equals(key)) {
            yamlKey = "url";
        } else if (USER_PROPERTY.equals(key)) {
            yamlKey = "username";
        } else if (PASSWORD_PROPERTY.equals(key)) {
            yamlKey = "password";
        } else {
            return null;
        }
        for (String line : yaml.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.startsWith(yamlKey + ":")) {
                return cleanYamlScalar(trimmed.substring((yamlKey + ":").length()).trim());
            }
        }
        return null;
    }

    /**
     * 清理简单 YAML 标量的引号和行内注释，避免把字面量注释带入连接配置。
     */
    private static String cleanYamlScalar(String value) {
        String cleaned = value;
        int commentIndex = cleaned.indexOf(" #");
        if (commentIndex >= 0) {
            cleaned = cleaned.substring(0, commentIndex).trim();
        }
        if ((cleaned.startsWith("\"") && cleaned.endsWith("\""))
                || (cleaned.startsWith("'") && cleaned.endsWith("'"))) {
            cleaned = cleaned.substring(1, cleaned.length() - 1);
        }
        return cleaned;
    }

    /**
     * 解析 Spring 常见占位符，优先取 JVM 参数，再取环境变量，最后使用默认值。
     */
    private static String resolveSpringPlaceholder(String value) {
        if (!value.startsWith("${") || !value.endsWith("}")) {
            return value;
        }
        String expression = value.substring(2, value.length() - 1);
        String[] parts = expression.split(":", 2);
        String configured = System.getProperty(parts[0]);
        if (configured == null || configured.trim().isEmpty()) {
            configured = System.getenv(parts[0]);
        }
        if (configured != null && !configured.trim().isEmpty()) {
            return configured.trim();
        }
        return parts.length > 1 ? parts[1] : "";
    }

    /**
     * 按 UTF-8 读取 classpath 资源，不在异常消息中携带资源内容。
     */
    private static String readClasspathResource(String path) throws Exception {
        InputStream inputStream = RealMysqlIntegrationSupport.class.getClassLoader().getResourceAsStream(path);
        if (inputStream == null) {
            return null;
        }
        try (InputStream input = inputStream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024];
            int length;
            while ((length = input.read(buffer)) != -1) {
                output.write(buffer, 0, length);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
