package com.aicode.saas.common;

import com.aicode.saas.security.RateLimitExceededException;
import com.aicode.saas.service.CommercialEntitlementDeniedException;
import com.aicode.saas.service.CommercialLimitExceededException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理器，将业务异常转换为统一 JSON 响应。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 处理真实运行模式关键依赖故障，返回 503 并保持错误信息脱敏。
     */
    @ExceptionHandler(RuntimeDependencyUnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public ApiResponse<Void> handleRuntimeDependencyUnavailable(RuntimeDependencyUnavailableException exception) {
        LOGGER.warn("真实运行依赖不可用: {}", exception.getMessage());
        return ApiResponse.fail(503, exception.getMessage());
    }

    /**
     * 处理正式商用功能权益拒绝，返回稳定业务码和升级建议供前端展示。
     */
    @ExceptionHandler(CommercialEntitlementDeniedException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<?> handleCommercialEntitlementDenied(CommercialEntitlementDeniedException exception) {
        return ApiResponse.fail(4601, exception.getMessage(), exception.toResponseData());
    }

    /**
     * 处理正式商用用量超限，返回模块、当前用量、限制值和升级建议。
     */
    @ExceptionHandler(CommercialLimitExceededException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<?> handleCommercialLimitExceeded(CommercialLimitExceededException exception) {
        return ApiResponse.fail(4602, exception.getMessage(), exception.toResponseData());
    }

    /**
     * 处理乐观并发冲突，返回 409 和稳定刷新重试建议。
     */
    @ExceptionHandler(ConcurrentModificationException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiResponse<?> handleConcurrentModification(ConcurrentModificationException exception) {
        return ApiResponse.fail(409, exception.getMessage(), exception.toResponseData());
    }

    /**
     * 处理参数和业务状态异常，避免异常堆栈直接暴露给前端。
     */
    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleBusinessException(RuntimeException exception) {
        return ApiResponse.fail(400, exception.getMessage());
    }

    /**
     * 处理公开认证动作限流异常，返回 429 让客户端和网关按配额耗尽语义处理。
     */
    @ExceptionHandler(RateLimitExceededException.class)
    @ResponseStatus(HttpStatus.TOO_MANY_REQUESTS)
    public ApiResponse<Void> handleRateLimitExceeded(RateLimitExceededException exception) {
        return ApiResponse.fail(429, exception.getMessage());
    }

    /**
     * 处理服务端权限断言失败，保持租户和平台接口的 JSON 错误结构一致。
     */
    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ApiResponse<Void> handleAccessDenied(AccessDeniedException exception) {
        return ApiResponse.fail(403, exception.getMessage());
    }

    /**
     * 兜底处理未预期异常，服务端记录堆栈但前端只接收脱敏后的统一错误。
     */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleUnexpectedException(Exception exception) {
        LOGGER.error("未处理的系统异常", exception);
        return ApiResponse.fail(500, "系统内部错误");
    }
}
