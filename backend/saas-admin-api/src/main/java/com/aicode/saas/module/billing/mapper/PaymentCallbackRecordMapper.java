package com.aicode.saas.module.billing.mapper;

import com.aicode.saas.module.billing.model.PaymentCallbackRecord;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 支付回调记录 Mapper，用于写入每次支付成功或失败回调的处理留痕。
 */
@Mapper
public interface PaymentCallbackRecordMapper extends BaseMapper<PaymentCallbackRecord> {
}
