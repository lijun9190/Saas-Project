package com.aicode.saas;

import com.aicode.saas.module.security.mapper.JwtInvalidatedTokenMapper;
import com.aicode.saas.module.security.mapper.PasswordResetTokenMapper;
import com.aicode.saas.module.security.model.JwtInvalidatedToken;
import com.aicode.saas.module.security.model.PasswordResetToken;
import com.aicode.saas.security.JwtTokenInvalidationService;
import com.aicode.saas.security.PasswordResetTokenService;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.BadSqlGrammarException;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Date;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 安全状态持久化测试，验证登出黑名单和密码重置令牌优先写入数据库存储。
 */
class SecurityStatePersistenceTest {

    /**
     * 验证 JWT 登出失效状态会写入 Mapper，服务重启后可通过数据库继续拒绝旧 Token。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPersistInvalidatedJwtHash() {
        JwtInvalidatedTokenMapper mapper = mock(JwtInvalidatedTokenMapper.class);
        ObjectProvider<JwtInvalidatedTokenMapper> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mapper);
        JwtTokenInvalidationService service = new JwtTokenInvalidationService(provider);

        service.invalidate("signed-token-value", new Date(System.currentTimeMillis() + 60_000));

        ArgumentCaptor<JwtInvalidatedToken> captor = ArgumentCaptor.forClass(JwtInvalidatedToken.class);
        verify(mapper).delete(any(Wrapper.class));
        verify(mapper).deleteById("619f48f2ccc27a7c29321456d1344f7f48a156125c6b1c47210d762959fac1f6");
        verify(mapper).insert(captor.capture());
        Assertions.assertEquals("619f48f2ccc27a7c29321456d1344f7f48a156125c6b1c47210d762959fac1f6",
                captor.getValue().getTokenHash());
    }

    /**
     * 验证密码重置令牌从持久化存储消费，删除成功后才返回账号上下文。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldConsumePasswordResetTokenFromPersistentStore() {
        PasswordResetTokenMapper mapper = mock(PasswordResetTokenMapper.class);
        ObjectProvider<PasswordResetTokenMapper> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mapper);
        PasswordResetTokenService service = new PasswordResetTokenService(provider);
        String token = "reset-token-value";
        String tokenHash = "86e01be8f3cbb0abf8b06ae31da0fd5669ba13d80856e588941fbc543056247a";
        when(mapper.selectById(tokenHash)).thenReturn(new PasswordResetToken(tokenHash,
                "recover-user@example.com", 30L, 300L, LocalDateTime.now().plusMinutes(10)));
        when(mapper.deleteById(tokenHash)).thenReturn(1);

        PasswordResetTokenService.PasswordResetTokenRecord record =
                service.consume("recover-user@example.com", token);

        verify(mapper, never()).delete(any(Wrapper.class));
        verify(mapper).deleteById(tokenHash);
        Assertions.assertEquals(30L, record.getUserId());
        Assertions.assertEquals(300L, record.getTenantId());
    }

    /**
     * 验证 JWT 黑名单读取不再同步清理数据库，避免每次认证请求都触发 DELETE 写操作。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldNotCleanupExpiredJwtRowsOnHotPathLookup() {
        JwtInvalidatedTokenMapper mapper = mock(JwtInvalidatedTokenMapper.class);
        ObjectProvider<JwtInvalidatedTokenMapper> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mapper);
        JwtTokenInvalidationService service = new JwtTokenInvalidationService(provider);

        service.isInvalidated("signed-token-value");

        verify(mapper, never()).delete(any(Wrapper.class));
    }

    /**
     * 验证 JWT 黑名单表缺失时认证查询回退到内存状态，避免阻断所有受保护接口。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFallbackToMemoryWhenJwtInvalidationTableMissingOnLookup() {
        JwtInvalidatedTokenMapper mapper = mock(JwtInvalidatedTokenMapper.class);
        ObjectProvider<JwtInvalidatedTokenMapper> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mapper);
        when(mapper.selectById(any())).thenThrow(missingTableException());
        JwtTokenInvalidationService service = new JwtTokenInvalidationService(provider);

        Assertions.assertFalse(service.isInvalidated("signed-token-value"));
    }

    /**
     * 验证 JWT 黑名单表缺失时登出写入内存兜底，当前进程内仍会拒绝刚登出的 Token。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFallbackToMemoryWhenJwtInvalidationTableMissingOnInvalidate() {
        JwtInvalidatedTokenMapper mapper = mock(JwtInvalidatedTokenMapper.class);
        ObjectProvider<JwtInvalidatedTokenMapper> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mapper);
        when(mapper.delete(any(Wrapper.class))).thenThrow(missingTableException());
        when(mapper.selectById(any())).thenThrow(missingTableException());
        JwtTokenInvalidationService service = new JwtTokenInvalidationService(provider);

        service.invalidate("signed-token-value", new Date(System.currentTimeMillis() + 60_000));

        Assertions.assertTrue(service.isInvalidated("signed-token-value"));
    }

    /**
     * 构造表缺失异常，模拟本地数据库尚未执行安全状态补丁脚本的运行态。
     */
    private BadSqlGrammarException missingTableException() {
        return new BadSqlGrammarException("select", "select * from auth_jwt_invalidated_token",
                new SQLException("Table does not exist"));
    }
}
