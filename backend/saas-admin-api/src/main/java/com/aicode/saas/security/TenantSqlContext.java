package com.aicode.saas.security;

/**
 * 租户 SQL 线程上下文，为 MyBatis 租户拦截器提供可信租户编号或显式绕过原因。
 */
public final class TenantSqlContext {
    private static final ThreadLocal<State> CURRENT = new ThreadLocal<>();

    /**
     * 工具类不允许实例化，所有状态都限定在当前请求或任务线程。
     */
    private TenantSqlContext() {
    }

    /**
     * 打开指定租户作用域，关闭时恢复进入前的上下文。
     */
    public static Scope openTenant(Long tenantId) {
        if (tenantId == null || tenantId <= 0L) {
            throw new IllegalArgumentException("租户编号无效");
        }
        State previous = CURRENT.get();
        CURRENT.set(new State(tenantId, null));
        return new Scope(previous);
    }

    /**
     * 打开显式跨租户绕过作用域，原因用于审计和问题定位，禁止空原因静默跳过。
     */
    public static Scope openBypass(String reason) {
        if (reason == null || reason.trim().isEmpty()) {
            throw new IllegalArgumentException("租户隔离绕过原因不能为空");
        }
        State previous = CURRENT.get();
        CURRENT.set(new State(null, reason.trim()));
        return new Scope(previous);
    }

    /**
     * 返回当前租户编号，无租户或处于绕过状态时立即拒绝租户表访问。
     */
    public static Long requireTenantId() {
        State state = CURRENT.get();
        if (state == null || state.tenantId == null || state.bypassReason != null) {
            throw new IllegalStateException("当前数据库操作缺少租户上下文");
        }
        return state.tenantId;
    }

    /**
     * 判断当前线程是否处于显式跨租户绕过作用域。
     */
    public static boolean isBypassed() {
        State state = CURRENT.get();
        return state != null && state.bypassReason != null;
    }

    /**
     * 判断当前线程是否绑定有效租户，供请求边界和测试检查上下文生命周期。
     */
    public static boolean hasTenant() {
        State state = CURRENT.get();
        return state != null && state.tenantId != null && state.bypassReason == null;
    }

    /**
     * 返回当前绕过原因，非绕过状态返回空值。
     */
    public static String currentBypassReason() {
        State state = CURRENT.get();
        return state == null ? null : state.bypassReason;
    }

    /**
     * 清理当前线程上下文，主要用于请求结束保护和测试线程复用。
     */
    public static void clear() {
        CURRENT.remove();
    }

    /**
     * 可关闭作用域，确保异常路径也能恢复进入前的租户状态。
     */
    public static final class Scope implements AutoCloseable {
        private final State previous;
        private boolean closed;

        /**
         * 保存进入作用域前的状态，支持租户和绕过作用域安全嵌套。
         */
        private Scope(State previous) {
            this.previous = previous;
        }

        /**
         * 恢复上一层状态，多次关闭按幂等方式忽略。
         */
        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    /**
     * 当前线程状态，只保存租户编号或绕过原因中的一种。
     */
    private static final class State {
        private final Long tenantId;
        private final String bypassReason;

        /**
         * 创建不可变线程状态，防止作用域执行过程中被外部修改。
         */
        private State(Long tenantId, String bypassReason) {
            this.tenantId = tenantId;
            this.bypassReason = bypassReason;
        }
    }
}
