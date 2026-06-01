package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.FieldRule;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 字段规则 Mapper，负责读取和写入租户字段必填与显隐规则。
 */
@Mapper
public interface FieldRuleMapper extends BaseMapper<FieldRule> {
}
