package com.aicode.saas;

import com.aicode.saas.module.crm.model.OfflineDraft;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 离线草稿模型测试，验证移动端草稿的基础字段默认值稳定。
 */
class OfflineDraftModelTest {

    /**
     * 验证新建草稿默认处于 draft 状态，并记录最后编辑时间用于恢复提示排序。
     */
    @Test
    void shouldCreateOfflineDraftWithDefaultDraftStatusAndEditedTime() {
        OfflineDraft draft = new OfflineDraft(1L, 88L, 10L, "lead", null,
                "/tenant/crm/leads", "{\"name\":\"样例线索\"}", null, null);

        assertEquals(88L, draft.getTenantId());
        assertEquals(10L, draft.getUserId());
        assertEquals("lead", draft.getObjectType());
        assertEquals("/tenant/crm/leads", draft.getSourcePage());
        assertEquals("{\"name\":\"样例线索\"}", draft.getDraftContentJson());
        assertEquals("draft", draft.getSubmitStatus());
        assertNotNull(draft.getLastEditedAt());
        assertNotNull(draft.getCreatedAt());
        assertNotNull(draft.getUpdatedAt());
    }
}
