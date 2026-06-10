package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.SalesRegion;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 销售区域 Mapper，负责 crm_sales_region 表的基础持久化。
 */
@Mapper
public interface SalesRegionMapper extends BaseMapper<SalesRegion> {
}
