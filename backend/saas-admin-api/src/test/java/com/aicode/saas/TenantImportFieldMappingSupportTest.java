package com.aicode.saas;

import com.aicode.saas.service.TenantImportFieldMappingSupport;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 导入字段映射解析辅助类测试，覆盖正式导入解析层使用的表头到目标字段转换规则。
 */
class TenantImportFieldMappingSupportTest {

    /**
     * 验证可视化映射优先于对象默认表头别名，支持用户自定义 CSV 表头。
     */
    @Test
    void shouldPreferVisualMappingForCustomHeaders() {
        Map<String, Object> fieldMapping = row("客户列", "name", "来源列", "source");

        assertEquals(Arrays.asList("name", "source"), TenantImportFieldMappingSupport.fieldsByIndex(
                Arrays.asList("客户列", "来源列"), aliases(), fieldMapping));
    }

    /**
     * 验证有 CSV 表头上下文时可以兼容旧版 targetField -> header 映射方向。
     */
    @Test
    void shouldDisambiguateLegacyDirectionWithCsvHeaders() {
        Map<String, Object> fieldMapping = row("name", "source");

        assertEquals(Arrays.asList("name"), TenantImportFieldMappingSupport.fieldsByIndex(
                Arrays.asList("source"), aliases(), fieldMapping));
    }

    /**
     * 验证显式映射的目标字段必须来自当前对象导入字段白名单。
     */
    @Test
    void shouldRejectMappingOutsideAliasWhitelist() {
        Map<String, Object> fieldMapping = row("客户列", "drop table crm_customer");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> TenantImportFieldMappingSupport.fieldsByIndex(
                        Arrays.asList("客户列"), aliases(), fieldMapping));

        assertEquals("字段映射不在导入模板白名单内", error.getMessage());
    }

    /**
     * 构造测试用字段别名，模拟客户导入字段白名单。
     */
    private Map<String, String> aliases() {
        Map<String, String> aliases = new LinkedHashMap<>();
        aliases.put("客户名称", "name");
        aliases.put("name", "name");
        aliases.put("客户来源", "source");
        aliases.put("source", "source");
        return aliases;
    }

    /**
     * 构造保持插入顺序的测试行数据。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            row.put(String.valueOf(values[i]), values[i + 1]);
        }
        return row;
    }
}
