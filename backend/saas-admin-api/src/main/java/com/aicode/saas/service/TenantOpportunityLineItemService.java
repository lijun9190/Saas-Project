package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.OpportunityLineItemMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.ProductMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityLineItem;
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
 * 商机产品明细服务，负责保存明细并同步商机金额汇总。
 */
@Service
public class TenantOpportunityLineItemService {
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<ProductMapper> productMapperProvider;
    private final ObjectProvider<OpportunityLineItemMapper> lineItemMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入商机明细依赖，产品和商机都必须在当前租户内读取。
     */
    @Autowired
    public TenantOpportunityLineItemService(ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                            ObjectProvider<ProductMapper> productMapperProvider,
                                            ObjectProvider<OpportunityLineItemMapper> lineItemMapperProvider,
                                            ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.productMapperProvider = productMapperProvider;
        this.lineItemMapperProvider = lineItemMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 查询商机产品明细，先校验商机在当前租户内存在。
     */
    public List<Map<String, Object>> opportunityLineItems(Long tenantId, Long currentUserId,
                                                          String roleCode, Long opportunityId) {
        loadTenantOpportunity(tenantId, opportunityId);
        List<OpportunityLineItem> items = requireLineItemMapper().selectList(new QueryWrapper<OpportunityLineItem>()
                .eq("tenant_id", tenantId)
                .eq("opportunity_id", opportunityId)
                .orderByAsc("id"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (items == null) {
            return rows;
        }
        for (OpportunityLineItem item : items) {
            if (item != null && tenantId.equals(item.getTenantId()) && opportunityId.equals(item.getOpportunityId())) {
                rows.add(lineItemRow(item));
            }
        }
        return rows;
    }

    /**
     * 保存商机产品明细，采用整体替换方式保证前端编辑后的汇总金额一致。
     */
    public Map<String, Object> saveOpportunityLineItems(Long tenantId, Long actorUserId, String roleCode,
                                                        Long opportunityId, List<Map<String, Object>> items) {
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("商机产品明细不能为空");
        }
        validateLineItemInputs(items);
        loadTenantOpportunity(tenantId, opportunityId);
        requireLineItemMapper().delete(new QueryWrapper<OpportunityLineItem>()
                .eq("tenant_id", tenantId)
                .eq("opportunity_id", opportunityId));
        long totalAmount = 0L;
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> raw : items) {
            OpportunityLineItem item = buildLineItem(tenantId, opportunityId, raw);
            totalAmount += item.getAmountCent();
            requireLineItemMapper().insert(item);
            rows.add(lineItemRow(item));
        }
        requireOpportunityMapper().update(null, new UpdateWrapper<Opportunity>()
                .set("amount_cent", totalAmount)
                .eq("tenant_id", tenantId)
                .eq("id", opportunityId));
        writeAudit(tenantId, actorUserId, "opportunity.line_items_saved",
                "商机 " + opportunityId + " 保存产品明细，金额=" + totalAmount);
        return row("opportunityId", opportunityId, "totalAmountCent", totalAmount, "items", rows);
    }

    /**
     * 前置校验明细基础字段，让用户输入错误优先于组件缺失或数据归属错误返回。
     */
    private void validateLineItemInputs(List<Map<String, Object>> items) {
        for (Map<String, Object> raw : items) {
            longValue(raw.get("productId"), "产品不能为空");
            positiveInt(raw.get("quantity"), "数量必须大于 0");
            if (raw.containsKey("unitPriceCent")) {
                nonNegativeLong(raw.get("unitPriceCent"), "单价不能小于 0");
            }
            if (raw.containsKey("discountRate")) {
                positiveInt(raw.get("discountRate"), "折扣必须大于 0");
            }
        }
    }

    /**
     * 构造商机明细，产品名称和默认价格来自当前租户产品目录。
     */
    private OpportunityLineItem buildLineItem(Long tenantId, Long opportunityId, Map<String, Object> raw) {
        Long productId = longValue(raw.get("productId"), "产品不能为空");
        int quantity = positiveInt(raw.get("quantity"), "数量必须大于 0");
        Product product = requireProductMapper().selectOne(new QueryWrapper<Product>()
                .eq("tenant_id", tenantId)
                .eq("id", productId)
                .eq("status", "active"));
        if (product == null) {
            throw new IllegalArgumentException("产品不存在或已停用");
        }
        Long unitPriceCent = raw.containsKey("unitPriceCent")
                ? nonNegativeLong(raw.get("unitPriceCent"), "单价不能小于 0")
                : product.getStandardPriceCent();
        int discountRate = raw.containsKey("discountRate")
                ? positiveInt(raw.get("discountRate"), "折扣必须大于 0")
                : 100;
        long amountCent = unitPriceCent * quantity * discountRate / 100;
        return new OpportunityLineItem(null, tenantId, opportunityId, productId, product.getName(),
                quantity, unitPriceCent, discountRate, amountCent);
    }

    private Map<String, Object> lineItemRow(OpportunityLineItem item) {
        return row("id", item.getId(), "tenantId", item.getTenantId(), "opportunityId", item.getOpportunityId(),
                "productId", item.getProductId(), "productName", item.getProductName(),
                "quantity", item.getQuantity(), "unitPriceCent", item.getUnitPriceCent(),
                "discountRate", item.getDiscountRate(), "amountCent", item.getAmountCent(),
                "createdAt", item.getCreatedAt());
    }

    private Opportunity loadTenantOpportunity(Long tenantId, Long opportunityId) {
        Opportunity opportunity = requireOpportunityMapper().selectOne(new QueryWrapper<Opportunity>()
                .eq("tenant_id", tenantId)
                .eq("id", opportunityId));
        if (opportunity == null) {
            throw new IllegalArgumentException("商机不存在或不属于当前企业");
        }
        return opportunity;
    }

    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机查询组件不可用");
        }
        return mapper;
    }

    private ProductMapper requireProductMapper() {
        ProductMapper mapper = productMapperProvider == null ? null : productMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("产品目录组件不可用");
        }
        return mapper;
    }

    private OpportunityLineItemMapper requireLineItemMapper() {
        OpportunityLineItemMapper mapper = lineItemMapperProvider == null ? null : lineItemMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机产品明细组件不可用");
        }
        return mapper;
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private Long longValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return Long.valueOf(String.valueOf(value).trim());
    }

    private int positiveInt(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        int parsed = Integer.parseInt(String.valueOf(value).trim());
        if (parsed <= 0) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    private Long nonNegativeLong(Object value, String message) {
        long parsed = Long.parseLong(String.valueOf(value).trim());
        if (parsed < 0) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
