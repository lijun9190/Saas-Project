package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.ObjectSharing;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * CRM 对象协作 Mapper，负责 crm_object_sharing 通用共享关系读写。
 */
@Mapper
public interface ObjectSharingMapper extends BaseMapper<ObjectSharing> {
}
