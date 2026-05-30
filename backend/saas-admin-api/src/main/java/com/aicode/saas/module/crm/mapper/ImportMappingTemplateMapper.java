package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.ImportMappingTemplate;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 导入字段映射模板 Mapper，所有查询必须附加租户边界。
 */
@Mapper
public interface ImportMappingTemplateMapper extends BaseMapper<ImportMappingTemplate> {
}
