package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.RecycleBinRecordMapper;
import com.aicode.saas.module.crm.model.RecycleBinRecord;
import com.aicode.saas.service.TenantRecycleBinService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户回收站服务测试，验证软删除记录和恢复状态按租户隔离。
 */
class TenantRecycleBinServiceTest {

    /**
     * 验证放入回收站只写回收站记录，不物理删除业务对象。
     */
    @Test
    void shouldMoveObjectToRecycleBinRecord() {
        RecycleBinRecordMapper mapper = mock(RecycleBinRecordMapper.class);
        TenantRecycleBinService service = new TenantRecycleBinService(provider(mapper));

        Map<String, Object> result = service.moveToRecycleBin(88L, 20L, "customer", 301L, "{\"name\":\"A\"}");

        assertEquals("deleted", result.get("status"));
        ArgumentCaptor<RecycleBinRecord> captor = ArgumentCaptor.forClass(RecycleBinRecord.class);
        verify(mapper).insert(captor.capture());
        assertEquals(88L, captor.getValue().getTenantId());
        assertEquals(301L, captor.getValue().getObjectId());
    }

    /**
     * 验证恢复回收站记录时只将状态改为 restored，并保留恢复操作者。
     */
    @Test
    void shouldRestoreRecycleBinRecord() {
        RecycleBinRecordMapper mapper = mock(RecycleBinRecordMapper.class);
        when(mapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new RecycleBinRecord(9L, 88L, "lead", 401L, "{\"name\":\"L\"}", 20L));
        TenantRecycleBinService service = new TenantRecycleBinService(provider(mapper));

        Map<String, Object> result = service.restore(88L, 30L, 9L);

        assertEquals("restored", result.get("status"));
        ArgumentCaptor<RecycleBinRecord> captor = ArgumentCaptor.forClass(RecycleBinRecord.class);
        verify(mapper).updateById(captor.capture());
        assertEquals(30L, captor.getValue().getRestoredBy());
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
