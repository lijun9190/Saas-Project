package com.aicode.saas;

import com.aicode.saas.module.crm.model.Lead;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 线索队列分配模型测试，验证队列状态和经理复核状态的默认值与流转方法。
 */
class LeadQueueAssignmentModelTest {

    /**
     * 验证新线索默认未入队且无需复核，避免旧线索创建流程被迫进入新队列流程。
     */
    @Test
    void shouldDefaultLeadQueueAssignmentFields() {
        Lead lead = new Lead(301L, 88L, "官网线索", "官网", null);

        assertEquals("unqueued", lead.getQueueStatus());
        assertEquals("none", lead.getAssignmentReviewStatus());
    }

    /**
     * 验证线索可进入队列并在分配完成后保留队列编号和 assigned 状态。
     */
    @Test
    void shouldMarkLeadQueueAssigned() {
        Lead lead = new Lead(301L, 88L, "官网线索", "官网", null);

        lead.enterQueue(11L);
        lead.markQueueAssigned(11L);

        assertEquals(11L, lead.getQueueId());
        assertEquals("assigned", lead.getQueueStatus());
    }

    /**
     * 验证经理复核状态可在站内留痕，本轮只记录状态和复核人，不接外部审批系统。
     */
    @Test
    void shouldRecordAssignmentReviewResult() {
        Lead lead = new Lead(301L, 88L, "官网线索", "官网", null);

        lead.markAssignmentReviewPending(11L, "超容量需复核");
        lead.reviewAssignment("approved", 10L, "同意分配");

        assertEquals("assigned", lead.getQueueStatus());
        assertEquals("approved", lead.getAssignmentReviewStatus());
        assertEquals(10L, lead.getAssignmentReviewedByUserId());
        assertEquals("同意分配", lead.getAssignmentReviewRemark());
        assertNotNull(lead.getAssignmentReviewedAt());
    }
}
