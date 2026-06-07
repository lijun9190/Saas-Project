package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.TenantDictionaryItem;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 租户业务字典项 Mapper，负责受控业务字典配置的基础读写。
 */
@Mapper
public interface TenantDictionaryItemMapper extends BaseMapper<TenantDictionaryItem> {
}
