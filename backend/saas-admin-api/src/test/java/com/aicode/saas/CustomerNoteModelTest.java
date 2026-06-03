package com.aicode.saas;

import com.aicode.saas.module.crm.model.CustomerNote;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 客户备注模型测试，验证软删除字段默认值便于历史备注兼容。
 */
class CustomerNoteModelTest {

    /**
     * 验证新建备注默认未删除，删除人和删除时间为空。
     */
    @Test
    void shouldCreateCustomerNoteAsNotDeletedByDefault() {
        CustomerNote note = new CustomerNote(1L, 88L, 501L, 20L, "跟进记录");

        assertFalse(note.isDeleted());
        assertNull(note.getDeletedAt());
        assertNull(note.getDeletedBy());
    }
}
