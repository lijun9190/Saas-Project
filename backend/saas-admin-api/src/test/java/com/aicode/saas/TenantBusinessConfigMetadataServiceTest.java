package com.aicode.saas;

import com.aicode.saas.service.TenantBusinessConfigMetadataService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 租户业务化配置元数据服务测试，验证配置中心以业务对象、表单字段和影响范围组织配置。
 */
class TenantBusinessConfigMetadataServiceTest {

    /**
     * 验证元数据覆盖阶段、字段、必填规则、编号规则和业务阈值，并声明权限、恢复默认和安全边界。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExposeBusinessConfigMetadataWithoutRawJsonOrSqlCapabilities() {
        TenantBusinessConfigMetadataService service = new TenantBusinessConfigMetadataService();

        Map<String, Object> metadata = service.metadata("tenant", "tenant_admin");

        List<Map<String, Object>> groups = (List<Map<String, Object>>) metadata.get("groups");
        Map<String, Object> security = (Map<String, Object>) metadata.get("security");
        assertTrue(groups.stream().anyMatch(group -> "stage".equals(group.get("configCategory"))
                && "阶段配置".equals(group.get("displayName"))
                && Boolean.TRUE.equals(group.get("restorable"))));
        assertTrue(groups.stream().anyMatch(group -> "field".equals(group.get("configCategory"))
                && "字段显示与必填".equals(group.get("displayName"))));
        assertTrue(groups.stream().anyMatch(group -> "numbering".equals(group.get("configCategory"))
                && ((List<Map<String, Object>>) group.get("fields")).stream()
                .anyMatch(field -> "datePattern".equals(field.get("fieldCode"))
                        && "select".equals(field.get("inputType")))));
        assertTrue(groups.stream().anyMatch(group -> "business_rule".equals(group.get("configCategory"))
                && ((List<Map<String, Object>>) group.get("fields")).stream()
                .anyMatch(field -> "number".equals(field.get("inputType"))
                        && Integer.valueOf(1).equals(field.get("minValue")))));
        assertEquals("crm.config.view", security.get("viewPermission"));
        assertEquals("crm.config.manage", security.get("managePermission"));
        assertEquals("crm.config.restore", security.get("restorePermission"));
        assertEquals(Boolean.FALSE, security.get("allowSql"));
        assertEquals(Boolean.FALSE, security.get("allowScript"));
        assertEquals(Boolean.FALSE, security.get("allowDynamicDbField"));
    }
}
