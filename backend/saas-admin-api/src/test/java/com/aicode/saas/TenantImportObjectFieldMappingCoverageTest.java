package com.aicode.saas;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 对象导入字段映射覆盖测试，防止新增可视化映射只在通用预检生效而对象导入解析层遗漏。
 */
class TenantImportObjectFieldMappingCoverageTest {

    /**
     * 验证八类对象导入服务都通过统一映射解析器消费 body.fieldMapping。
     */
    @Test
    void shouldUseVisualFieldMappingInAllObjectImportParsers() throws Exception {
        List<String> serviceFiles = Arrays.asList(
                "TenantCustomerImportService.java",
                "TenantContactImportService.java",
                "TenantLeadImportService.java",
                "TenantOpportunityImportService.java",
                "TenantContractImportService.java",
                "TenantTicketImportService.java",
                "TenantVisitImportService.java",
                "TenantFollowTaskImportService.java"
        );
        for (String serviceFile : serviceFiles) {
            String source = new String(Files.readAllBytes(Paths.get(
                    "src/main/java/com/aicode/saas/service/" + serviceFile)), StandardCharsets.UTF_8);
            assertTrue(source.contains("body.get(\"fieldMapping\")"), serviceFile + " 未读取字段映射");
            assertTrue(source.contains("TenantImportFieldMappingSupport.fieldsByIndex"),
                    serviceFile + " 未复用统一字段映射解析器");
        }
    }
}
