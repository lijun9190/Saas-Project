package com.aicode.saas.module.billing.mapper;

import com.aicode.saas.module.billing.model.RefundRecord;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 订单退款记录 Mapper，用于写入平台人工退款处理结果。
 */
@Mapper
public interface RefundRecordMapper extends BaseMapper<RefundRecord> {
}
