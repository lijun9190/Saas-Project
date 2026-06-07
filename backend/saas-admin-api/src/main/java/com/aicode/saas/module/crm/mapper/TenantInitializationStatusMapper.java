package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.TenantInitializationStatus;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 租户初始化状态 Mapper，持久化默认模板应用结果和可重试错误状态。
 */
@Mapper
public interface TenantInitializationStatusMapper extends BaseMapper<TenantInitializationStatus> {
}
