package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.IndustryTemplate;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 行业模板 Mapper，负责读取预置 CRM 行业模板。
 */
@Mapper
public interface IndustryTemplateMapper extends BaseMapper<IndustryTemplate> {
}
