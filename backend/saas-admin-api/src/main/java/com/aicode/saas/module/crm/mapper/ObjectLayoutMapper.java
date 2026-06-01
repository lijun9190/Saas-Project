package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.ObjectLayout;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 对象布局 Mapper，负责保存租户 CRM 对象页面布局配置。
 */
@Mapper
public interface ObjectLayoutMapper extends BaseMapper<ObjectLayout> {
}
