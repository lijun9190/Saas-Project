package com.aicode.saas.module.security.mapper;

import com.aicode.saas.module.security.model.PasswordResetToken;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * 密码重置令牌 Mapper，负责一次性重置令牌摘要的基础增删改查。
 */
public interface PasswordResetTokenMapper extends BaseMapper<PasswordResetToken> {
}
