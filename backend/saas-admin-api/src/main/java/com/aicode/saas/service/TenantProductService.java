package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ProductBundleItemMapper;
import com.aicode.saas.module.crm.mapper.ProductMapper;
import com.aicode.saas.module.crm.mapper.ProductStatusHistoryMapper;
import com.aicode.saas.module.crm.mapper.ProductVersionMapper;
import com.aicode.saas.module.crm.model.Product;
import com.aicode.saas.module.crm.model.ProductBundleItem;
import com.aicode.saas.module.crm.model.ProductStatusHistory;
import com.aicode.saas.module.crm.model.ProductVersion;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 租户产品目录服务，负责产品或服务的列表、新增和状态维护。
 */
@Service
public class TenantProductService {
    private final ObjectProvider<ProductMapper> productMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<ProductVersionMapper> productVersionMapperProvider;
    private final ObjectProvider<ProductBundleItemMapper> productBundleItemMapperProvider;
    private final ObjectProvider<ProductStatusHistoryMapper> productStatusHistoryMapperProvider;

    /**
     * 注入产品目录依赖，所有写入都以服务端租户编号为边界。
     */
    public TenantProductService(ObjectProvider<ProductMapper> productMapperProvider,
                                ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this(productMapperProvider, auditLogMapperProvider, null, null, null);
    }

    /**
     * 注入产品目录、价格版本、组合成员和启停历史依赖，支持 P0.5 产品版本化闭环。
     */
    @Autowired
    public TenantProductService(ObjectProvider<ProductMapper> productMapperProvider,
                                ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                ObjectProvider<ProductVersionMapper> productVersionMapperProvider,
                                ObjectProvider<ProductBundleItemMapper> productBundleItemMapperProvider,
                                ObjectProvider<ProductStatusHistoryMapper> productStatusHistoryMapperProvider) {
        this.productMapperProvider = productMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.productVersionMapperProvider = productVersionMapperProvider;
        this.productBundleItemMapperProvider = productBundleItemMapperProvider;
        this.productStatusHistoryMapperProvider = productStatusHistoryMapperProvider;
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
        List<ProductVersion> versions = loadVersions(tenantId);
        List<ProductBundleItem> bundleItems = loadBundleItems(tenantId);
        List<ProductStatusHistory> statusHistories = loadStatusHistories(tenantId);
        for (Product product : products) {
            if (product != null && tenantId.equals(product.getTenantId())) {
                rows.add(productRow(product, versions, bundleItems, statusHistories));
            }
        }
        return rows;
    }

    /**
     * 新增当前租户产品，产品编码和价格由服务端校验后写入。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createTenantProduct(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String productType = normalizeProductType(body.get("productType"));
        Product product = new Product(null, tenantId,
                stringValue(body.get("name"), "产品名称不能为空"),
                stringValue(body.get("productCode"), "产品编码不能为空"),
                productType,
                nonNegativeLong(body.get("standardPriceCent"), "标准价不能小于 0"),
                optionalString(body.get("unit"), "个"),
                "active",
                optionalString(body.get("description"), null));
        List<ProductBundleItem> validatedBundleItems = validateBundleItems(tenantId, product, body.get("bundleItems"));
        requireProductMapper().insert(product);
        writeInitialVersion(tenantId, product, body);
        writeBundleItems(product, validatedBundleItems);
        writeAudit(tenantId, actorUserId, "product.created", "新增产品 " + product.getProductCode());
        return productRow(product, null, validatedBundleItems, null);
    }

    /**
     * 更新产品状态，停用产品只影响后续选择，不删除历史商机和报价快照。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateTenantProductStatus(Long tenantId, Long actorUserId, Long productId, String status) {
        String normalizedStatus = normalizeStatus(status);
        Product product = requireProductMapper().selectOne(new QueryWrapper<Product>()
                .eq("tenant_id", tenantId)
                .eq("id", productId));
        if (product == null || !tenantId.equals(product.getTenantId())) {
            throw new IllegalArgumentException("产品不存在或不属于当前企业");
        }
        int updated = requireProductMapper().update(null, new UpdateWrapper<Product>()
                .set("status", normalizedStatus)
                .eq("tenant_id", tenantId)
                .eq("id", productId));
        if (updated <= 0) {
            throw new IllegalArgumentException("产品不存在或不属于当前企业");
        }
        writeStatusHistory(tenantId, actorUserId, product, normalizedStatus);
        writeAudit(tenantId, actorUserId, "product.status_changed", "产品 " + productId + " 状态更新为 " + normalizedStatus);
        return row("id", productId, "tenantId", tenantId, "status", normalizedStatus);
    }

    private Map<String, Object> productRow(Product product) {
        return productRow(product, null, null, null);
    }

    /**
     * 组装产品目录行，包含价格版本、组合成员和启停历史摘要。
     */
    private Map<String, Object> productRow(Product product, List<ProductVersion> versions,
                                           List<ProductBundleItem> bundleItems,
                                           List<ProductStatusHistory> statusHistories) {
        List<Map<String, Object>> productVersions = versionRows(product.getId(), versions);
        List<Map<String, Object>> productBundleItems = bundleRows(product.getId(), bundleItems);
        List<Map<String, Object>> productStatusHistories = historyRows(product.getId(), statusHistories);
        int currentVersionNo = productVersions.isEmpty() ? 1
                : intValue(productVersions.get(0).get("versionNo"), 1);
        return row("id", product.getId(), "tenantId", product.getTenantId(), "name", product.getName(),
                "productCode", product.getProductCode(), "productType", product.getProductType(),
                "standardPriceCent", product.getStandardPriceCent(), "unit", product.getUnit(),
                "status", product.getStatus(), "description", product.getDescription(),
                "currentVersionNo", currentVersionNo, "priceVersionCount", productVersions.size(),
                "priceVersions", productVersions, "bundleItems", productBundleItems,
                "statusHistory", productStatusHistories,
                "createdAt", product.getCreatedAt(), "updatedAt", product.getUpdatedAt());
    }

    private String normalizeProductType(Object value) {
        String type = optionalString(value, "service");
        if (!"service".equals(type) && !"goods".equals(type) && !"bundle".equals(type)) {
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

    /**
     * 校验组合成员只引用当前租户启用产品，并把成员名称保存为快照。
     */
    @SuppressWarnings("unchecked")
    private List<ProductBundleItem> validateBundleItems(Long tenantId, Product product, Object bundleItemsValue) {
        List<Map<String, Object>> requested = new ArrayList<>();
        if (bundleItemsValue instanceof List) {
            for (Object item : (List<Object>) bundleItemsValue) {
                if (item instanceof Map) {
                    requested.add((Map<String, Object>) item);
                }
            }
        }
        if (!"bundle".equals(product.getProductType())) {
            return new ArrayList<>();
        }
        Set<Long> requestedIds = new HashSet<>();
        Map<Long, Integer> quantityByProductId = new LinkedHashMap<>();
        for (Map<String, Object> item : requested) {
            Long productId = positiveLong(item.get("productId"));
            if (productId != null) {
                requestedIds.add(productId);
                quantityByProductId.put(productId, positiveInt(item.get("quantity"), 1));
            }
        }
        if (requestedIds.isEmpty()) {
            throw new IllegalArgumentException("组合产品至少需要一个当前企业启用成员");
        }
        Map<Long, Product> activeProducts = activeProductMap(tenantId, requestedIds);
        List<ProductBundleItem> items = new ArrayList<>();
        for (Long productId : requestedIds) {
            Product component = activeProducts.get(productId);
            if (component != null) {
                items.add(new ProductBundleItem(null, tenantId, product.getId(), productId,
                        component.getName(), quantityByProductId.get(productId)));
            }
        }
        if (items.isEmpty()) {
            throw new IllegalArgumentException("组合产品至少需要一个当前企业启用成员");
        }
        return items;
    }

    /**
     * 查询请求中的启用产品，Mapper 返回后仍按租户、状态和编号二次过滤。
     */
    private Map<Long, Product> activeProductMap(Long tenantId, Set<Long> productIds) {
        List<Product> products = requireProductMapper().selectList(new QueryWrapper<Product>()
                .eq("tenant_id", tenantId)
                .eq("status", "active")
                .in("id", productIds));
        Map<Long, Product> rows = new HashMap<>();
        if (products == null) {
            return rows;
        }
        for (Product product : products) {
            if (product != null && tenantId.equals(product.getTenantId())
                    && "active".equals(product.getStatus()) && productIds.contains(product.getId())) {
                rows.put(product.getId(), product);
            }
        }
        return rows;
    }

    /**
     * 创建产品时同步写入第一版价格，历史报价和合同后续读取明细快照不受价格变动影响。
     */
    private void writeInitialVersion(Long tenantId, Product product, Map<String, Object> body) {
        ProductVersionMapper mapper = optionalProductVersionMapper();
        if (mapper != null) {
            mapper.insert(new ProductVersion(null, tenantId, product.getId(), 1,
                    product.getStandardPriceCent(), optionalString(body.get("effectiveDate"), null),
                    null, optionalString(body.get("priceChangeReason"), "初始价格")));
        }
    }

    /**
     * 写入组合成员，产品插入后才能拿到组合产品编号。
     */
    private void writeBundleItems(Product product, List<ProductBundleItem> bundleItems) {
        ProductBundleItemMapper mapper = optionalProductBundleItemMapper();
        if (mapper == null || bundleItems == null) {
            return;
        }
        for (ProductBundleItem item : bundleItems) {
            mapper.insert(new ProductBundleItem(null, item.getTenantId(), product.getId(),
                    item.getComponentProductId(), item.getComponentProductName(), item.getQuantity()));
        }
    }

    /**
     * 写入产品启停历史，停用只控制后续选择，历史商机、报价和合同继续保留快照。
     */
    private void writeStatusHistory(Long tenantId, Long actorUserId, Product product, String toStatus) {
        ProductStatusHistoryMapper mapper = optionalProductStatusHistoryMapper();
        if (mapper != null) {
            mapper.insert(new ProductStatusHistory(null, tenantId, product.getId(), product.getStatus(),
                    toStatus, actorUserId, "产品状态调整"));
        }
    }

    private List<ProductVersion> loadVersions(Long tenantId) {
        ProductVersionMapper mapper = optionalProductVersionMapper();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<ProductVersion> rows = mapper.selectList(new QueryWrapper<ProductVersion>()
                .eq("tenant_id", tenantId).orderByDesc("version_no"));
        return rows == null ? new ArrayList<ProductVersion>() : rows;
    }

    private List<ProductBundleItem> loadBundleItems(Long tenantId) {
        ProductBundleItemMapper mapper = optionalProductBundleItemMapper();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<ProductBundleItem> rows = mapper.selectList(new QueryWrapper<ProductBundleItem>()
                .eq("tenant_id", tenantId).orderByAsc("bundle_product_id").orderByAsc("id"));
        return rows == null ? new ArrayList<ProductBundleItem>() : rows;
    }

    private List<ProductStatusHistory> loadStatusHistories(Long tenantId) {
        ProductStatusHistoryMapper mapper = optionalProductStatusHistoryMapper();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<ProductStatusHistory> rows = mapper.selectList(new QueryWrapper<ProductStatusHistory>()
                .eq("tenant_id", tenantId).orderByDesc("created_at"));
        return rows == null ? new ArrayList<ProductStatusHistory>() : rows;
    }

    private List<Map<String, Object>> versionRows(Long productId, List<ProductVersion> versions) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (versions == null) {
            return rows;
        }
        for (ProductVersion version : versions) {
            if (version != null && sameId(productId, version.getProductId())) {
                rows.add(row("id", version.getId(), "versionNo", version.getVersionNo(),
                        "priceCent", version.getPriceCent(), "effectiveDate", version.getEffectiveDate(),
                        "expireDate", version.getExpireDate(), "changeReason", version.getChangeReason()));
            }
        }
        return rows;
    }

    private List<Map<String, Object>> bundleRows(Long productId, List<ProductBundleItem> bundleItems) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (bundleItems == null) {
            return rows;
        }
        for (ProductBundleItem item : bundleItems) {
            if (item != null && sameId(productId, item.getBundleProductId())) {
                rows.add(row("id", item.getId(), "componentProductId", item.getComponentProductId(),
                        "componentProductName", item.getComponentProductName(), "quantity", item.getQuantity()));
            }
        }
        return rows;
    }

    private List<Map<String, Object>> historyRows(Long productId, List<ProductStatusHistory> histories) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (histories == null) {
            return rows;
        }
        for (ProductStatusHistory history : histories) {
            if (history != null && sameId(productId, history.getProductId())) {
                rows.add(row("id", history.getId(), "fromStatus", history.getFromStatus(),
                        "toStatus", history.getToStatus(), "changedByUserId", history.getChangedByUserId(),
                        "changeReason", history.getChangeReason(), "createdAt", history.getCreatedAt()));
            }
        }
        return rows;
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

    private ProductVersionMapper optionalProductVersionMapper() {
        return productVersionMapperProvider == null ? null : productVersionMapperProvider.getIfAvailable();
    }

    private ProductBundleItemMapper optionalProductBundleItemMapper() {
        return productBundleItemMapperProvider == null ? null : productBundleItemMapperProvider.getIfAvailable();
    }

    private ProductStatusHistoryMapper optionalProductStatusHistoryMapper() {
        return productStatusHistoryMapperProvider == null ? null : productStatusHistoryMapperProvider.getIfAvailable();
    }

    private Long positiveLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        Long parsed = Long.valueOf(String.valueOf(value).trim());
        return parsed <= 0 ? null : parsed;
    }

    private int positiveInt(Object value, int fallback) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return fallback;
        }
        int parsed = Integer.parseInt(String.valueOf(value).trim());
        return parsed <= 0 ? fallback : parsed;
    }

    private int intValue(Object value, int fallback) {
        if (value == null) {
            return fallback;
        }
        return value instanceof Number ? ((Number) value).intValue() : Integer.parseInt(String.valueOf(value));
    }

    private boolean sameId(Long left, Long right) {
        return left == null ? right == null : left.equals(right);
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
