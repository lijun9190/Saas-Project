package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ProductMapper;
import com.aicode.saas.module.crm.model.Product;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户产品目录服务，负责产品或服务的列表、新增和状态维护。
 */
@Service
public class TenantProductService {
    private final ObjectProvider<ProductMapper> productMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入产品目录依赖，所有写入都以服务端租户编号为边界。
     */
    @Autowired
    public TenantProductService(ObjectProvider<ProductMapper> productMapperProvider,
                                ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.productMapperProvider = productMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 查询当前租户产品目录，可按状态过滤，异常跨租户数据会被二次过滤。
     */
    public List<Map<String, Object>> tenantProducts(Long tenantId, String status) {
        QueryWrapper<Product> query = new QueryWrapper<Product>().eq("tenant_id", tenantId).orderByDesc("created_at");
        if (status != null && !status.trim().isEmpty()) {
            query.eq("status", status.trim());
        }
        List<Product> products = requireProductMapper().selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        if (products == null) {
            return rows;
        }
        for (Product product : products) {
            if (product != null && tenantId.equals(product.getTenantId())) {
                rows.add(productRow(product));
            }
        }
        return rows;
    }

    /**
     * 新增当前租户产品，产品编码和价格由服务端校验后写入。
     */
    public Map<String, Object> createTenantProduct(Long tenantId, Long actorUserId, Map<String, Object> body) {
        Product product = new Product(null, tenantId,
                stringValue(body.get("name"), "产品名称不能为空"),
                stringValue(body.get("productCode"), "产品编码不能为空"),
                normalizeProductType(body.get("productType")),
                nonNegativeLong(body.get("standardPriceCent"), "标准价不能小于 0"),
                optionalString(body.get("unit"), "个"),
                "active",
                optionalString(body.get("description"), null));
        requireProductMapper().insert(product);
        writeAudit(tenantId, actorUserId, "product.created", "新增产品 " + product.getProductCode());
        return productRow(product);
    }

    /**
     * 更新产品状态，停用产品只影响后续选择，不删除历史商机和报价快照。
     */
    public Map<String, Object> updateTenantProductStatus(Long tenantId, Long actorUserId, Long productId, String status) {
        String normalizedStatus = normalizeStatus(status);
        int updated = requireProductMapper().update(null, new UpdateWrapper<Product>()
                .set("status", normalizedStatus)
                .eq("tenant_id", tenantId)
                .eq("id", productId));
        if (updated <= 0) {
            throw new IllegalArgumentException("产品不存在或不属于当前企业");
        }
        writeAudit(tenantId, actorUserId, "product.status_changed", "产品 " + productId + " 状态更新为 " + normalizedStatus);
        return row("id", productId, "tenantId", tenantId, "status", normalizedStatus);
    }

    private Map<String, Object> productRow(Product product) {
        return row("id", product.getId(), "tenantId", product.getTenantId(), "name", product.getName(),
                "productCode", product.getProductCode(), "productType", product.getProductType(),
                "standardPriceCent", product.getStandardPriceCent(), "unit", product.getUnit(),
                "status", product.getStatus(), "description", product.getDescription(),
                "createdAt", product.getCreatedAt(), "updatedAt", product.getUpdatedAt());
    }

    private String normalizeProductType(Object value) {
        String type = optionalString(value, "service");
        if (!"service".equals(type) && !"goods".equals(type)) {
            throw new IllegalArgumentException("产品类型无效");
        }
        return type;
    }

    private String normalizeStatus(String value) {
        if (!"active".equals(value) && !"inactive".equals(value)) {
            throw new IllegalArgumentException("产品状态无效");
        }
        return value;
    }

    private Long nonNegativeLong(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return 0L;
        }
        long parsed = Long.parseLong(String.valueOf(value).trim());
        if (parsed < 0) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private String optionalString(Object value, String fallback) {
        return value == null || String.valueOf(value).trim().isEmpty() ? fallback : String.valueOf(value).trim();
    }

    private ProductMapper requireProductMapper() {
        ProductMapper mapper = productMapperProvider == null ? null : productMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("产品目录组件不可用");
        }
        return mapper;
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
