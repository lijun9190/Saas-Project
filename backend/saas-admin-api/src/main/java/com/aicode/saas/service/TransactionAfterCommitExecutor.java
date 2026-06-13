package com.aicode.saas.service;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 事务提交后执行器，用于延迟通知、自动化和活动同步等非关键副作用。
 */
public final class TransactionAfterCommitExecutor {

    private TransactionAfterCommitExecutor() {
    }

    /**
     * 在当前事务成功提交后执行任务；无事务上下文时立即执行以兼容单元测试和独立调用。
     */
    public static void execute(Runnable task) {
        if (task == null) {
            return;
        }
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()) {
            task.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /**
             * 仅在事务完成提交后触发旁路动作，回滚时不产生通知或自动化写入。
             */
            @Override
            public void afterCommit() {
                task.run();
            }
        });
    }
}
