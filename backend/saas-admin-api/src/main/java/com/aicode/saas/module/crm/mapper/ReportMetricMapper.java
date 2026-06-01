package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.ReportMetric;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 报表指标 Mapper，负责保存租户自定义指标配置。
 */
@Mapper
public interface ReportMetricMapper extends BaseMapper<ReportMetric> {
}
