package com.aicode.saas.module.billing.mapper;

import com.aicode.saas.module.billing.model.OrderHandlingRecord;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 订单处理历史 Mapper，用于写入和查询平台人工处理异常订单的每次结果。
 */
@Mapper
public interface OrderHandlingRecordMapper extends BaseMapper<OrderHandlingRecord> {
}
