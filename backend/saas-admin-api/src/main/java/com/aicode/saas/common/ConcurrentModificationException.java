package com.aicode.saas.common;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 并发修改异常，表示业务对象已被其他请求更新，需要客户端刷新后重试。
 */
public class ConcurrentModificationException extends IllegalStateException {
    public static final String ERROR_CODE = "CONCURRENT_MODIFICATION";
    private final String objectType;
    private final Long objectId;

    /**
     * 创建并发冲突异常，响应只返回对象标识和稳定处理建议。
     */
    public ConcurrentModificationException(String objectType, Long objectId) {
        super("数据已被其他操作更新，请刷新后重试");
        this.objectType = objectType;
        this.objectId = objectId;
    }

    /**
     * 构造前端可识别的稳定冲突数据。
     */
    public Map<String, Object> toResponseData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("errorCode", ERROR_CODE);
        data.put("objectType", objectType);
        data.put("objectId", objectId);
        data.put("suggestion", "refresh_and_retry");
        return data;
    }
}
