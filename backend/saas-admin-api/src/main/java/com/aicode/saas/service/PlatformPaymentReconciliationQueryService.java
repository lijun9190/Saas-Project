package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PaymentCallbackRecordMapper;
import com.aicode.saas.module.billing.model.PaymentCallbackRecord;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台支付对账查询服务，负责支付回调对账汇总、异常摘要和脱敏查看审计。
 */
@Service
public class PlatformPaymentReconciliationQueryService {
    @Autowired(required = false)
    private PaymentCallbackRecordMapper paymentCallbackRecordMapper;
    @Autowired
    private ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 默认构造方法供 Spring 注入可选 Mapper 和审计 Provider。
     */
    public PlatformPaymentReconciliationQueryService() {
    }

    /**
     * 直接构造时注入支付回调 Mapper 和审计 Provider，兼容控制台服务单元测试直接 new 的场景。
     */
    public PlatformPaymentReconciliationQueryService(PaymentCallbackRecordMapper paymentCallbackRecordMapper,
                                                     ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.paymentCallbackRecordMapper = paymentCallbackRecordMapper;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 汇总平台支付回调对账状态，先提供状态扫描和异常清单，后续再接入真实支付渠道账单文件。
     */
    public Map<String, Object> platformPaymentReconciliationSummary() {
        Map<String, Object> statusCounts = row("matched", 0, "duplicate", 0, "conflict", 0, "pending", 0);
        List<Map<String, Object>> issueCallbacks = new ArrayList<>();
        if (paymentCallbackRecordMapper == null) {
            return row("totalCallbackCount", 0,
                    "issueCallbackCount", 0,
                    "statusCounts", statusCounts,
                    "issueCallbacks", issueCallbacks);
        }
        List<PaymentCallbackRecord> callbacks = paymentCallbackRecordMapper.selectList(
                new QueryWrapper<PaymentCallbackRecord>().orderByDesc("created_at"));
        if (callbacks == null) {
            callbacks = new ArrayList<>();
        }
        for (PaymentCallbackRecord callback : callbacks) {
            String status = normalizedReconciliationStatus(callback.getReconciliationStatus());
            statusCounts.put(status, ((Number) statusCounts.get(status)).intValue() + 1);
            if (!"matched".equals(status)) {
                issueCallbacks.add(paymentReconciliationIssueRow(callback, status));
            }
        }
        return row("totalCallbackCount", callbacks.size(),
                "issueCallbackCount", issueCallbacks.size(),
                "statusCounts", statusCounts,
                "issueCallbacks", issueCallbacks);
    }

    /**
     * 查询平台支付对账汇总并写入脱敏查看审计，只记录数量和状态分布，避免支付流水和订单明细进入审计。
     */
    public Map<String, Object> platformPaymentReconciliationSummary(Long actorUserId) {
        Map<String, Object> summary = platformPaymentReconciliationSummary();
        writePlatformAuditLog(actorUserId, "platform.payment_reconciliation_summary_viewed",
                "平台查看支付对账汇总，" + paymentReconciliationSummaryAuditDetail(summary));
        return summary;
    }

    /**
     * 将对账状态收敛到平台支持的四类，未知状态按待核对处理。
     */
    public static String normalizedReconciliationStatus(String status) {
        if ("matched".equals(status) || "duplicate".equals(status) || "conflict".equals(status) || "pending".equals(status)) {
            return status;
        }
        return "pending";
    }

    /**
     * 生成支付对账汇总审计摘要，只保留聚合计数，不记录订单号、第三方流水、失败原因或原始回调来源。
     */
    @SuppressWarnings("unchecked")
    private String paymentReconciliationSummaryAuditDetail(Map<String, Object> summary) {
        Map<String, Object> statusCounts = (Map<String, Object>) summary.get("statusCounts");
        return "totalCallbackCount=" + safeLong(summary.get("totalCallbackCount"))
                + "，issueCallbackCount=" + safeLong(summary.get("issueCallbackCount"))
                + "，matchedCount=" + safeLong(statusCounts == null ? null : statusCounts.get("matched"))
                + "，duplicateCount=" + safeLong(statusCounts == null ? null : statusCounts.get("duplicate"))
                + "，conflictCount=" + safeLong(statusCounts == null ? null : statusCounts.get("conflict"))
                + "，pendingCount=" + safeLong(statusCounts == null ? null : statusCounts.get("pending"));
    }

    /**
     * 构造需要运营关注的回调摘要，不返回支付流水和原始回调来源，避免摘要页暴露过多排障细节。
     */
    private Map<String, Object> paymentReconciliationIssueRow(PaymentCallbackRecord callback, String status) {
        return row(
                "id", callback.getId(),
                "tenantId", callback.getTenantId(),
                "orderNo", callback.getOrderNo(),
                "channel", callback.getChannel(),
                "callbackStatus", callback.getCallbackStatus(),
                "failureReason", callback.getFailureReason(),
                "handledResult", callback.getHandledResult(),
                "reconciliationStatus", status,
                "createdAt", callback.getCreatedAt()
        );
    }

    /**
     * 写入平台侧关键操作审计日志，平台操作不绑定单一租户但必须保留操作者。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, null, actorUserId, action, detail));
    }

    /**
     * 将聚合字段转换为长整型，异常数据按 0 处理，避免单条脏数据影响审计记录。
     */
    private long safeLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return 0L;
        }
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
