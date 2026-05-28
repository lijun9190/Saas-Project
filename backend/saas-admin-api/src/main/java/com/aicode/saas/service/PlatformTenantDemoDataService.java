package com.aicode.saas.service;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 平台租户演示数据服务，集中保存无数据库场景下的平台租户兜底列表和临时编号状态。
 */
@Service
public class PlatformTenantDemoDataService {
    private final AtomicLong tenantIdGenerator = new AtomicLong(2L);
    private final List<Map<String, Object>> demoTenants = new ArrayList<>();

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
     * 返回共享演示租户列表引用，命令服务需要写入新租户，查询服务需要立即读取同一份状态。
     */
    public List<Map<String, Object>> demoTenants() {
        return demoTenants;
    }

    /**
     * 返回共享租户编号生成器，确保演示租户创建不会在不同服务实例间重复编号。
     */
    public AtomicLong tenantIdGenerator() {
        return tenantIdGenerator;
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
