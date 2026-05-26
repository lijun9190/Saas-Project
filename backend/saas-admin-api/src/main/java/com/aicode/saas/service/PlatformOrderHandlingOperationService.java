package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderHandlingRecordMapper;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.OrderHandlingRecord;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 平台异常订单处理服务，负责失败订单人工处理状态、处理历史和平台审计。
 */
@Service
public class PlatformOrderHandlingOperationService {
    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final OrderHandlingRecordMapper orderHandlingRecordMapper;

    /**
     * 注入异常订单处理所需 Mapper，处理历史 Mapper 缺失时仍保留订单主表和审计写入路径。
     */
    @Autowired
    public PlatformOrderHandlingOperationService(ObjectProvider<OrderMapper> orderMapperProvider,
                                                 ObjectProvider<TenantMapper> tenantMapperProvider,
                                                 ObjectProvider<PlanMapper> planMapperProvider,
                                                 ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                                 ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                 OrderHandlingRecordMapper orderHandlingRecordMapper) {
        this.orderMapperProvider = orderMapperProvider;
        this.tenantMapperProvider = tenantMapperProvider;
        this.planMapperProvider = planMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.orderHandlingRecordMapper = orderHandlingRecordMapper;
    }

    /**
     * 平台标记失败订单为已处理或忽略，记录人工处理结果并写入平台审计日志。
     */
    public Map<String, Object> updatePlatformOrderHandlingStatus(Long actorUserId, String orderNo, Map<String, Object> body) {
        String handlingStatus = normalizeOrderHandlingStatus(body.get("handlingStatus"));
        String handlingNote = stringValue(body.get("handlingNote"), "处理备注不能为空");
        OrderMapper orderMapper = requireOrderMapper();
        Order order = orderMapper.selectOne(new QueryWrapper<Order>().eq("order_no", orderNo));
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        if (!"failed".equals(order.getStatus())) {
            throw new IllegalStateException("只有失败订单允许进入处理流程");
        }
        order.updateHandling(handlingStatus, handlingNote, actorUserId);
        orderMapper.updateById(order);
        insertOrderHandlingRecord(order, handlingStatus, handlingNote, actorUserId);
        writePlatformAuditLog(actorUserId, "order.handling_updated",
                "订单 " + orderNo + " 处理状态更新为 " + handlingStatus + "，备注=" + handlingNote);
        return orderRow(order);
    }

    /**
     * 写入结构化订单处理历史；Mapper 不可用时保留订单主表和审计日志路径，兼容无数据库测试场景。
     */
    private void insertOrderHandlingRecord(Order order, String handlingStatus, String handlingNote, Long actorUserId) {
        if (orderHandlingRecordMapper == null) {
            return;
        }
        orderHandlingRecordMapper.insert(new OrderHandlingRecord(null, order.getTenantId(), order.getOrderNo(),
                handlingStatus, handlingNote, actorUserId));
    }

    /**
     * 规范化异常订单处理状态，只允许平台记录已处理或忽略两种结果。
     */
    private String normalizeOrderHandlingStatus(Object value) {
        String handlingStatus = optionalString(value);
        if ("resolved".equals(handlingStatus) || "ignored".equals(handlingStatus)) {
            return handlingStatus;
        }
        throw new IllegalArgumentException("处理状态只能是 resolved 或 ignored");
    }

    /**
     * 将真实订单记录转换为平台运营列表字段，并补齐租户名称和套餐名称方便人工核对。
     */
    private Map<String, Object> orderRow(Order order) {
        return row(
                "orderId", order.getId(),
                "tenantId", order.getTenantId(),
                "orderNo", order.getOrderNo(),
                "tenantName", tenantName(order.getTenantId()),
                "planCode", order.getPlanCode(),
                "planName", planName(order.getPlanCode()),
                "orderType", normalizedOrderType(order),
                "channel", order.getChannel(),
                "amountCent", order.getAmountCent(),
                "status", order.getStatus(),
                "providerTradeNo", order.getProviderTradeNo(),
                "failureReason", order.getFailureReason(),
                "handlingStatus", order.getHandlingStatus(),
                "handlingNote", order.getHandlingNote(),
                "handledBy", order.getHandledBy(),
                "handledByName", nullableActorName(order.getHandledBy()),
                "handledAt", order.getHandledAt(),
                "createdAt", order.getCreatedAt(),
                "paidAt", order.getPaidAt()
        );
    }

    /**
     * 规范化订单类型展示值，历史订单字段为空时按建表默认的新购订单处理。
     */
    private String normalizedOrderType(Order order) {
        if ("renewal".equals(order.getOrderType())) {
            return "renewal";
        }
        if ("upgrade".equals(order.getOrderType())) {
            return "upgrade";
        }
        return "purchase";
    }

    /**
     * 查询套餐名称，真实套餐缺失时保留套餐编码方便平台发现历史订单脏数据。
     */
    private String planName(String planCode) {
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null || planCode == null) {
            return "套餐-" + planCode;
        }
        Plan plan = planMapper.selectById(planCode);
        return plan == null ? "套餐-" + planCode : plan.getName();
    }

    /**
     * 查询租户名称，真实记录缺失时保留 ID 文案方便平台排查脏数据。
     */
    private String tenantName(Long tenantId) {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null || tenantId == null) {
            return "租户-" + tenantId;
        }
        Tenant tenant = tenantMapper.selectById(tenantId);
        return tenant == null ? "租户-" + tenantId : tenant.getName();
    }

    /**
     * 查询可为空的操作者姓名，订单尚未处理时不展示“用户-null”这类占位文本。
     */
    private String nullableActorName(Long userId) {
        if (userId == null) {
            return null;
        }
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null) {
            return "用户-" + userId;
        }
        UserAccount account = userAccountMapper.selectById(userId);
        return account == null ? "用户-" + userId : account.getName();
    }

    /**
     * 获取订单 Mapper，异常订单处理必须读取并更新真实订单，避免只返回前端假状态。
     */
    private OrderMapper requireOrderMapper() {
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            throw new IllegalStateException("订单查询组件不可用");
        }
        return orderMapper;
    }

    /**
     * 写入平台侧关键操作审计日志，平台操作不绑定单一租户但必须保留操作者。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, null, actorUserId, action, detail));
    }

    /**
     * 读取必填文本参数并做基础清洗，避免空备注进入异常订单处理记录。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选文本参数并做基础清洗，空字符串按未填写处理。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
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
