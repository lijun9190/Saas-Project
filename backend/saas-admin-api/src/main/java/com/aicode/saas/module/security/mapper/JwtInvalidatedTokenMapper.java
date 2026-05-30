package com.aicode.saas.module.security.mapper;

import com.aicode.saas.module.security.model.JwtInvalidatedToken;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * JWT 失效令牌 Mapper，负责持久化已登出 Token 摘要。
 */
public interface JwtInvalidatedTokenMapper extends BaseMapper<JwtInvalidatedToken> {
}
