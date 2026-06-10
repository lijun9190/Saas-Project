package com.aicode.saas;

import com.aicode.saas.service.TenantImportFailureRecorder;
import com.aicode.saas.service.TenantImportJobService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 导入失败记录器测试，验证失败状态使用独立事务并保存脱敏摘要。
 */
class TenantImportFailureRecorderTest {

    /**
     * 失败记录必须在 REQUIRES_NEW 事务中持久化，避免业务事务回滚覆盖失败状态。
     */
    @Test
    void shouldUseRequiresNewTransactionForFailurePersistence() throws Exception {
        Method method = TenantImportFailureRecorder.class.getMethod("recordFailure",
                Long.class, Long.class, String.class, Long.class, Throwable.class);
        Transactional transactional = method.getAnnotation(Transactional.class);

        assertEquals(Propagation.REQUIRES_NEW, transactional.propagation());
    }

    /**
     * 错误摘要不得保存密码、Token 等原始敏感内容。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPersistSanitizedFailureSummary() {
        TenantImportJobService jobService = mock(TenantImportJobService.class);
        when(jobService.markImportResult(eq(88L), eq(10L), eq("tenant_admin"),
                eq(77L), eq("import_failed"), org.mockito.ArgumentMatchers.any(String.class)))
                .thenReturn(java.util.Collections.emptyMap());
        TenantImportFailureRecorder recorder = new TenantImportFailureRecorder(provider(jobService));

        recorder.recordFailure(88L, 10L, "tenant_admin", 77L,
                new IllegalStateException("password=secret token=abc123 导入失败"));

        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(jobService).markImportResult(eq(88L), eq(10L), eq("tenant_admin"),
                eq(77L), eq("import_failed"), json.capture());
        assertTrue(json.getValue().contains("导入失败"));
        assertFalse(json.getValue().contains("secret"));
        assertFalse(json.getValue().contains("abc123"));
    }

    /**
     * 构造可返回指定依赖的 Provider。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
