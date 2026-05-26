package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 平台租户升级差价订单服务，负责基于服务端预览结果创建升级补款订单并写入审计。
 */
@Service
public class PlatformTenantUpgradeOrderService {
    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final PlatformTenantPlanChangePreviewService planChangePreviewService;
    private final AtomicLong orderNoGenerator;

    /**
     * Spring 注入构造方法，订单号生成器独立初始化，控制台服务直接构造时会传入共享生成器。
     */
    @Autowired
    public PlatformTenantUpgradeOrderService(ObjectProvider<OrderMapper> orderMapperProvider,
                                             ObjectProvider<TenantMapper> tenantMapperProvider,
                                             ObjectProvider<PlanMapper> planMapperProvider,
                                             ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                             ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                             PlatformTenantPlanChangePreviewService planChangePreviewService) {
        this(orderMapperProvider, tenantMapperProvider, planMapperProvider, userAccountMapperProvider,
                auditLogMapperProvider, planChangePreviewService, new AtomicLong(1000L));
    }

    /**
     * 直接构造时注入共享订单号生成器，兼容控制台服务单元测试直接 new 的场景。
     */
    public PlatformTenantUpgradeOrderService(ObjectProvider<OrderMapper> orderMapperProvider,
                                             ObjectProvider<TenantMapper> tenantMapperProvider,
                                             ObjectProvider<PlanMapper> planMapperProvider,
                                             ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                             ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                             PlatformTenantPlanChangePreviewService planChangePreviewService,
                                             AtomicLong orderNoGenerator) {
        this.orderMapperProvider = orderMapperProvider;
        this.tenantMapperProvider = tenantMapperProvider;
        this.planMapperProvider = planMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.planChangePreviewService = planChangePreviewService;
        this.orderNoGenerator = orderNoGenerator;
    }

    /**
     * 创建平台升级差价订单，订单金额复用服务端差价预览结果，避免前端传价影响真实账务。
     */
    public Map<String, Object> createPlatformTenantUpgradeOrder(Long actorUserId, Long tenantId, Map<String, Object> body) {
        Map<String, Object> preview = planChangePreviewService.previewPlatformTenantPlanChange(tenantId, body);
        if (!"upgrade".equals(preview.get("changeType")) || ((Number) preview.get("dueAmountCent")).intValue() <= 0) {
            throw new IllegalStateException("只有升级补差价允许创建支付订单");
        }
        String channel = String.valueOf(body.getOrDefault("channel", "manual"));
        String targetPlanCode = String.valueOf(preview.get("targetPlanCode"));
        int dueAmountCent = ((Number) preview.get("dueAmountCent")).intValue();
        Order order = new Order(null, tenantId, nextOrderNo(), targetPlanCode, "upgrade", channel, dueAmountCent);
        requireOrderMapper().insert(order);
        writePlatformAuditLog(actorUserId, "order.upgrade_created",
                "租户 " + tenantId + " 创建升级差价订单 " + order.getOrderNo()
                        + "，目标套餐=" + targetPlanCode + "，金额=" + dueAmountCent);
        return orderRow(order);
    }

    /**
     * 生成业务订单号，先保证本地唯一性，后续接入数据库唯一约束冲突重试。
     */
    private String nextOrderNo() {
        return "SO" + System.currentTimeMillis() + orderNoGenerator.incrementAndGet();
    }

    /**
     * 获取订单 Mapper，升级差价订单必须真实落库，不能只返回前端临时状态。
     */
    private OrderMapper requireOrderMapper() {
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            throw new IllegalStateException("订单查询组件不可用");
        }
        return orderMapper;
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
