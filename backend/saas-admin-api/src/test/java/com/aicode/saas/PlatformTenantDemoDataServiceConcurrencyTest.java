package com.aicode.saas;

import com.aicode.saas.service.PlatformTenantDemoDataService;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * 平台演示租户并发测试，验证快照隔离、原子创建和编号唯一性。
 */
class PlatformTenantDemoDataServiceConcurrencyTest {

    /**
     * 验证并发创建不会丢失租户或生成重复编号，读取快照也不会抛出并发修改异常。
     */
    @Test
    void shouldCreateAndReadDemoTenantsConcurrently() throws Exception {
        PlatformTenantDemoDataService service = new PlatformTenantDemoDataService();
        ExecutorService executor = Executors.newFixedThreadPool(12);
        try {
            List<Callable<Map<String, Object>>> tasks = new ArrayList<>();
            for (int index = 0; index < 100; index++) {
                final int taskIndex = index;
                tasks.add(() -> service.createTenant(tenantId -> row(
                        "tenantId", tenantId, "name", "企业" + taskIndex, "status", "active")));
                tasks.add(() -> {
                    service.snapshot();
                    return null;
                });
            }
            List<Future<Map<String, Object>>> futures = executor.invokeAll(tasks);
            Set<Long> createdIds = new HashSet<>();
            for (Future<Map<String, Object>> future : futures) {
                Map<String, Object> created = future.get();
                if (created != null) {
                    createdIds.add((Long) created.get("tenantId"));
                }
            }

            assertEquals(100, createdIds.size());
            assertEquals(102, service.snapshot().size());
        } finally {
            executor.shutdownNow();
        }
    }

    /**
     * 验证调用方修改快照集合或数据行不会污染服务内部状态。
     */
    @Test
    void shouldReturnDetachedDemoTenantSnapshot() {
        PlatformTenantDemoDataService service = new PlatformTenantDemoDataService();
        List<Map<String, Object>> snapshot = service.snapshot();
        snapshot.get(0).put("status", "inactive");
        snapshot.clear();

        List<Map<String, Object>> reloaded = service.snapshot();

        assertEquals(2, reloaded.size());
        assertFalse("inactive".equals(reloaded.get(0).get("status")));
    }

    /**
     * 构造测试数据行。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int index = 0; index < values.length; index += 2) {
            data.put(String.valueOf(values[index]), values[index + 1]);
        }
        return data;
    }
}
