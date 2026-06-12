package com.aicode.saas.service;

import com.aicode.saas.common.RuntimeDependencyUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 运行模式统一守卫，集中区分演示、测试和真实运行路径的故障处理语义。
 */
@Component
public class RuntimeModeGuard {
    public static final String DEMO = "demo";
    public static final String TEST = "test";
    public static final String REAL = "real";

    private final String mode;

    /**
     * 读取并校验运行模式，未知值直接阻止应用启动，避免误进入宽松模式。
     */
    public RuntimeModeGuard(@Value("${saas.runtime.mode:real}") String mode) {
        String normalizedMode = mode == null ? "" : mode.trim().toLowerCase();
        if (!DEMO.equals(normalizedMode) && !TEST.equals(normalizedMode) && !REAL.equals(normalizedMode)) {
            throw new IllegalStateException("saas.runtime.mode 只能是 demo、test 或 real");
        }
        this.mode = normalizedMode;
    }

    /**
     * 判断当前是否允许显式演示能力，测试模式只允许测试替身，不开放演示入口。
     */
    public boolean isDemoMode() {
        return DEMO.equals(mode);
    }

    /**
     * 判断当前是否为真实运行模式，关键依赖故障必须安全失败。
     */
    public boolean isRealMode() {
        return REAL.equals(mode);
    }

    /**
     * 在真实模式拒绝关键依赖缺失，演示和测试模式保留受控兼容行为。
     */
    public void requireDependency(Object dependency, String message) {
        if (dependency == null && isRealMode()) {
            throw new RuntimeDependencyUnavailableException(message);
        }
    }

    /**
     * 在真实模式禁止进入演示或内存兜底路径。
     */
    public void requireDemoFallbackAllowed(String message) {
        if (!isDemoMode()) {
            throw new RuntimeDependencyUnavailableException(message);
        }
    }

    public String getMode() {
        return mode;
    }
}
