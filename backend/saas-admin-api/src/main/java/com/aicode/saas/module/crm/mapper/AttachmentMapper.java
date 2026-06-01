package com.aicode.saas.module.crm.mapper;

import com.aicode.saas.module.crm.model.Attachment;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 通用附件 Mapper，负责 crm_attachment 表的基础读写。
 */
@Mapper
public interface AttachmentMapper extends BaseMapper<Attachment> {
}
