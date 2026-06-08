package com.aicode.saas.common;

/**
 * 统一接口响应对象，保证前端可以用一致结构处理成功和失败结果。
 */
public class ApiResponse<T> {
    private int code;
    private String message;
    private T data;

    /**
     * 创建响应对象，code 为 0 表示成功，非 0 表示业务失败。
     */
    public ApiResponse(int code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    /**
     * 返回成功响应，供 Controller 统一包装业务数据。
     */
    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(0, "success", data);
    }

    /**
     * 返回失败响应，供异常处理或权限失败时保持 JSON 结构一致。
     */
    public static <T> ApiResponse<T> fail(int code, String message) {
        return new ApiResponse<>(code, message, null);
    }

    /**
     * 返回带结构化业务数据的失败响应，用于前端展示稳定错误码和处理建议。
     */
    public static <T> ApiResponse<T> fail(int code, String message, T data) {
        return new ApiResponse<>(code, message, data);
    }

    public int getCode() { return code; }
    public String getMessage() { return message; }
    public T getData() { return data; }
}
