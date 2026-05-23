package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.MemberSalesTarget;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 成员销售目标 Mapper，负责 crm_member_sales_target 表的基础读写。
 */
@Mapper
public interface MemberSalesTargetMapper extends BaseMapper<MemberSalesTarget> {
}
