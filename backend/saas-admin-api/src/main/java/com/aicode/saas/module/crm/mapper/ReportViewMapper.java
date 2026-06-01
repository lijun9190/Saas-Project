package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.ReportView;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 报表视图 Mapper，负责保存个人和团队共享报表视图。
 */
@Mapper
public interface ReportViewMapper extends BaseMapper<ReportView> {
}
