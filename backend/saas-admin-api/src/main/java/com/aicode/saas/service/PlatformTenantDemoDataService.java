package com.aicode.saas.service;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

/**
 * 平台租户演示数据服务，集中保存无数据库场景下的平台租户兜底列表和临时编号状态。
 */
@Service
public class PlatformTenantDemoDataService {
    private final AtomicLong tenantIdGenerator = new AtomicLong(2L);
    private final List<Map<String, Object>> demoTenants = new ArrayList<>();
    private final Object stateLock = new Object();

    /**
     * 初始化平台后台默认演示租户，供查询、创建和统计兜底流程共享同一份内存状态。
     */
    public PlatformTenantDemoDataService() {
        demoTenants.add(row("tenantId", 1L, "name", "星河科技", "planCode", "free",
                "planName", "免费版", "status", "active", "usage", "18/20"));
        demoTenants.add(row("tenantId", 2L, "name", "北辰咨询", "planCode", "professional",
                "planName", "专业版", "status", "active", "usage", "316/5000"));
    }

    /**
     * 返回演示租户深拷贝快照，调用方不能修改服务内部集合或数据行。
     */
    public List<Map<String, Object>> snapshot() {
        synchronized (stateLock) {
            List<Map<String, Object>> snapshot = new ArrayList<>();
            for (Map<String, Object> tenant : demoTenants) {
                snapshot.add(new LinkedHashMap<>(tenant));
            }
            return snapshot;
        }
    }

    /**
     * 在单一同步边界内生成编号并追加租户，保证并发创建不重复、不丢失。
     */
    public Map<String, Object> createTenant(Function<Long, Map<String, Object>> tenantFactory) {
        if (tenantFactory == null) {
            throw new IllegalArgumentException("演示租户创建器不能为空");
        }
        synchronized (stateLock) {
            Long tenantId = tenantIdGenerator.incrementAndGet();
            Map<String, Object> tenant = tenantFactory.apply(tenantId);
            if (tenant == null) {
                throw new IllegalStateException("演示租户创建结果不能为空");
            }
            Map<String, Object> stored = new LinkedHashMap<>(tenant);
            stored.put("tenantId", tenantId);
            demoTenants.add(stored);
            return new LinkedHashMap<>(stored);
        }
    }

    /**
     * 构造演示数据行，保持和控制台其他演示数据一致的 Map 结构。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
