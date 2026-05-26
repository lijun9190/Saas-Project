package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.model.Order;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户待支付订单自动关单服务，负责关闭超过 mock 支付有效期的 pending 订单并写入平台审计。
 */
@Service
public class TenantPendingOrderAutoCloseService {
    private static final int MOCK_PAYMENT_EXPIRE_MINUTES = 30;

    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入订单和审计 Mapper Provider，兼容无数据库单元测试场景。
     */
    public TenantPendingOrderAutoCloseService(ObjectProvider<OrderMapper> orderMapperProvider,
                                              ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.orderMapperProvider = orderMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 使用当前时间扫描并关闭超过 mock 支付有效期的待支付订单。
     */
    public Map<String, Object> closeExpiredPendingBillingOrders() {
        return closeExpiredPendingBillingOrders(LocalDateTime.now());
    }

    /**
     * 按指定时间关闭过期待支付订单；仅处理 pending 订单，避免已支付或失败订单被自动流程回退。
     */
    public Map<String, Object> closeExpiredPendingBillingOrders(LocalDateTime now) {
        LocalDateTime effectiveNow = now == null ? LocalDateTime.now() : now;
        OrderMapper orderMapper = requireOrderMapper();
        List<Order> orders = orderMapper.selectList(new QueryWrapper<Order>().eq("status", "pending"));
        if (orders == null) {
            orders = new ArrayList<>();
        }
        List<String> closedOrderNos = new ArrayList<>();
        for (Order order : orders) {
            if (!isExpiredPendingBillingOrder(order, effectiveNow)) {
                continue;
            }
            order.markClosed("支付超时自动关单");
            orderMapper.updateById(order);
            closedOrderNos.add(order.getOrderNo());
        }
        if (!closedOrderNos.isEmpty()) {
            writePlatformAuditLog(null, "order.auto_closed",
                    "自动关闭过期待支付订单 " + closedOrderNos.size() + " 笔，订单=" + String.join(",", closedOrderNos));
        }
        return row(
                "checkedCount", orders.size(),
                "closedCount", closedOrderNos.size(),
                "paymentExpireMinutes", MOCK_PAYMENT_EXPIRE_MINUTES,
                "closedOrderNos", closedOrderNos
        );
    }

    /**
     * 获取订单 Mapper，自动关单必须真实更新订单状态，避免只返回任务结果。
     */
    private OrderMapper requireOrderMapper() {
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            throw new IllegalStateException("订单查询组件不可用");
        }
        return orderMapper;
    }

    /**
     * 判断订单是否超过 mock 支付有效期，缺少创建时间的历史脏数据先跳过，避免误关单。
     */
    private boolean isExpiredPendingBillingOrder(Order order, LocalDateTime now) {
        if (order == null || !"pending".equals(order.getStatus()) || order.getCreatedAt() == null) {
            return false;
        }
        LocalDateTime expiresAt = order.getCreatedAt().plusMinutes(MOCK_PAYMENT_EXPIRE_MINUTES);
        return !expiresAt.isAfter(now);
    }

    /**
     * 写入平台侧自动关单审计，Mapper 缺失时保持静默兼容无数据库测试场景。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, null, actorUserId, action, detail));
    }

    /**
     * 生成稳定顺序的 Map，便于接口响应和测试断言保持一致。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
