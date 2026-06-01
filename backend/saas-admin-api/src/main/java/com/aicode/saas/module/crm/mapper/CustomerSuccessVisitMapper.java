package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.CustomerSuccessVisit;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 客户成功回访 Mapper，负责读取和写入站内回访记录。
 */
@Mapper
public interface CustomerSuccessVisitMapper extends BaseMapper<CustomerSuccessVisit> {
}
