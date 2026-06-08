package com.aicode.saas;

import com.aicode.saas.service.support.ConsoleAuditDetailSanitizer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 控制台审计详情脱敏组件测试，验证公共脱敏规则集中维护。
 */
class ConsoleAuditDetailSanitizerTest {

    /**
     * 验证历史审计详情包含密码摘要或 Token 等敏感关键词时会被统一替换。
     */
    @Test
    void shouldSanitizeSensitiveAuditDetail() {
        assertEquals("[敏感审计详情已脱敏]",
                ConsoleAuditDetailSanitizer.sanitize("平台用户 10 密码已重置，passwordHash=[REDACTED]"));
        assertEquals("[敏感审计详情已脱敏]",
                ConsoleAuditDetailSanitizer.sanitize("第三方回调 token=[REDACTED]"));
    }

    /**
     * 验证普通运营审计详情保持原文，空详情继续返回 null。
     */
    @Test
    void shouldKeepSafeAuditDetail() {
        assertNull(ConsoleAuditDetailSanitizer.sanitize(null));
        assertEquals("平台租户 88 状态更新为 inactive",
                ConsoleAuditDetailSanitizer.sanitize("平台租户 88 状态更新为 inactive"));
    }

    /**
     * 验证手机号和邮箱可按字段级规则脱敏，审计详情不得保留完整联系方式。
     */
    @Test
    void shouldMaskContactFieldsInDisplayAndAuditDetail() {
        assertEquals("138****5678", ConsoleAuditDetailSanitizer.maskContactField("13812345678"));
        assertEquals("sa***@example.com", ConsoleAuditDetailSanitizer.maskContactField("sales@example.com"));
        assertEquals("客户联系方式 手机=138****5678 邮箱=sa***@example.com",
                ConsoleAuditDetailSanitizer.sanitize("客户联系方式 手机=13812345678 邮箱=sales@example.com"));
    }

    /**
     * 验证运营备注可复用敏感凭据识别规则，在落库前拒绝密码、Token、密钥或外部凭据。
     */
    @Test
    void shouldDetectSensitiveCredentialsBeforePersistingOpsNotes() {
        assertEquals(true, ConsoleAuditDetailSanitizer.containsSensitiveCredential("客户发来 token=abc"));
        assertEquals(true, ConsoleAuditDetailSanitizer.containsSensitiveCredential("临时密码 123456"));
        assertEquals(true, ConsoleAuditDetailSanitizer.containsSensitiveCredential("private key 等待处理"));
        assertEquals(true, ConsoleAuditDetailSanitizer.containsSensitiveCredential("外部凭据已转交"));
        assertEquals(true, ConsoleAuditDetailSanitizer.containsSensitiveCredential("客户提供收款凭据截图"));
        assertEquals(true, ConsoleAuditDetailSanitizer.containsSensitiveCredential("包含外部支付信息 payment receipt"));
        assertEquals(false, ConsoleAuditDetailSanitizer.containsSensitiveCredential("下周二完成管理员培训"));
    }
}
