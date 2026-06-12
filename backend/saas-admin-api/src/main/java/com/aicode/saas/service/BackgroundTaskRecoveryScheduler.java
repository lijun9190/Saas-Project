package com.aicode.saas.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 后台任务恢复调度器，定期回收失去心跳的执行中任务。
 */
@Component
public class BackgroundTaskRecoveryScheduler {
    private static final Logger LOGGER = LoggerFactory.getLogger(BackgroundTaskRecoveryScheduler.class);
    private final BackgroundTaskService backgroundTaskService;

    /**
     * 注入统一任务服务，调度器只处理状态恢复，不直接执行业务载荷。
     */
    public BackgroundTaskRecoveryScheduler(BackgroundTaskService backgroundTaskService) {
        this.backgroundTaskService = backgroundTaskService;
    }

    /**
     * 每分钟检查五分钟未更新心跳的任务，按有限重试规则转入待重试或失败。
     */
    @Scheduled(fixedDelayString = "${saas.background-task.recovery-delay-ms:60000}")
    public void recoverTimedOutTasks() {
        try {
            backgroundTaskService.recoverTimedOut(LocalDateTime.now().minusMinutes(5));
        } catch (RuntimeException ex) {
            // 调度失败保留明确告警并等待下一轮重试，不能让调度线程把本轮异常误判为恢复成功。
            LOGGER.warn("后台任务超时恢复失败，将在下一调度周期重试: errorType={}",
                    ex.getClass().getSimpleName());
        }
    }
}
