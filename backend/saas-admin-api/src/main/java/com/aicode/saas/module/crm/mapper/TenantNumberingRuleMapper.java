package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.TenantNumberingRule;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 租户自动编号规则 Mapper，负责编号规则的基础读写和序列回写。
 */
@Mapper
public interface TenantNumberingRuleMapper extends BaseMapper<TenantNumberingRule> {
}
