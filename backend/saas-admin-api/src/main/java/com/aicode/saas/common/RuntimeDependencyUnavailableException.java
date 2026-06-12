package com.aicode.saas.common;

/**
 * 真实运行模式关键依赖不可用异常，用于阻止演示数据或默认值掩盖系统故障。
 */
public class RuntimeDependencyUnavailableException extends IllegalStateException {

    /**
     * 使用面向业务的脱敏消息创建异常，禁止携带连接串、SQL 或内部路径。
     */
    public RuntimeDependencyUnavailableException(String message) {
        super(message);
    }
}
