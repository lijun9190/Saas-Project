package com.aicode.saas;

import com.aicode.saas.module.crm.model.LeadQueue;
import com.aicode.saas.module.crm.model.QueueMember;
import com.aicode.saas.module.crm.model.SalesRegion;
import com.baomidou.mybatisplus.annotation.TableName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 区域队列模型测试，验证分配规则基础对象的表名映射和安全默认值。
 */
class AssignmentRegionQueueModelTest {

    /**
     * 验证销售区域模型绑定租户区域表，并默认启用以便新建后可参与规则配置。
     */
    @Test
    void shouldMapSalesRegionTableAndDefaultStatus() {
        SalesRegion region = new SalesRegion(1L, 88L, "east", "华东区", 10L, 7L);

        assertEquals("crm_sales_region", SalesRegion.class.getAnnotation(TableName.class).value());
        assertEquals(88L, region.getTenantId());
        assertEquals("east", region.getRegionCode());
        assertEquals("华东区", region.getRegionName());
        assertEquals(10L, region.getOwnerUserId());
        assertEquals("active", region.getStatus());
        assertEquals(7L, region.getCreatedByUserId());
        assertNotNull(region.getCreatedAt());
        assertNotNull(region.getUpdatedAt());
    }

    /**
     * 验证线索队列模型默认使用线索对象、启用状态和保守容量，供后续领取限制复用。
     */
    @Test
    void shouldMapLeadQueueTableAndDefaultCapacity() {
        LeadQueue queue = new LeadQueue(2L, 88L, "inbound", "官网线索", 1L, 7L);

        assertEquals("crm_lead_queue", LeadQueue.class.getAnnotation(TableName.class).value());
        assertEquals(88L, queue.getTenantId());
        assertEquals("inbound", queue.getQueueCode());
        assertEquals("官网线索", queue.getQueueName());
        assertEquals(1L, queue.getRegionId());
        assertEquals("lead", queue.getObjectScope());
        assertEquals(100, queue.getPriority());
        assertEquals(50, queue.getDefaultCapacity());
        assertEquals(20, queue.getClaimLimit());
        assertEquals("active", queue.getStatus());
        assertEquals(7L, queue.getCreatedByUserId());
        assertNotNull(queue.getCreatedAt());
        assertNotNull(queue.getUpdatedAt());
    }

    /**
     * 验证队列成员模型记录容量、当前负载和轮询权重，为后续自动分配候选人计算提供基础。
     */
    @Test
    void shouldMapQueueMemberTableAndDefaultCapacity() {
        QueueMember member = new QueueMember(3L, 88L, 2L, 20L);

        assertEquals("crm_queue_member", QueueMember.class.getAnnotation(TableName.class).value());
        assertEquals(88L, member.getTenantId());
        assertEquals(2L, member.getQueueId());
        assertEquals(20L, member.getMemberUserId());
        assertEquals(50, member.getCapacity());
        assertEquals(0, member.getCurrentLoad());
        assertEquals(1, member.getRoundRobinWeight());
        assertEquals("active", member.getStatus());
        assertNotNull(member.getCreatedAt());
        assertNotNull(member.getUpdatedAt());
    }
}
