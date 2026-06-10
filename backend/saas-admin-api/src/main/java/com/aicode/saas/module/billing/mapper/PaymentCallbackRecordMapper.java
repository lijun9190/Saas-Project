package com.aicode.saas.module.billing.mapper;

import com.aicode.saas.module.billing.model.PaymentCallbackRecord;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Update;

/**
 * 支付回调记录 Mapper，用于写入每次支付成功或失败回调的处理留痕。
 */
@Mapper
public interface PaymentCallbackRecordMapper extends BaseMapper<PaymentCallbackRecord> {

    /**
     * 依赖数据库唯一键原子抢占可信回调，重复渠道流水返回 0 而不抛出异常。
     */
    @Insert("INSERT IGNORE INTO billing_payment_callback "
            + "(tenant_id, order_no, channel, callback_status, provider_trade_no, failure_reason, raw_source, "
            + "handled_result, callback_key, reconciliation_status, created_at) VALUES "
            + "(#{tenantId}, #{orderNo}, #{channel}, #{callbackStatus}, #{providerTradeNo}, #{failureReason}, "
            + "#{rawSource}, #{handledResult}, #{callbackKey}, #{reconciliationStatus}, #{createdAt})")
    int insertTrustedCallbackIfAbsent(PaymentCallbackRecord record);

    /**
     * 按回调唯一键写回最终状态机结果，供平台对账识别匹配、重复和终态冲突。
     */
    @Update("UPDATE billing_payment_callback SET handled_result = #{handledResult}, "
            + "reconciliation_status = #{reconciliationStatus} WHERE callback_key = #{callbackKey}")
    int updateHandlingResult(PaymentCallbackRecord record);
}
