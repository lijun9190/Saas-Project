package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.RecycleBinRecordMapper;
import com.aicode.saas.module.crm.model.RecycleBinRecord;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 租户回收站服务，负责记录软删除对象并支持恢复记录状态。
 */
@Service
public class TenantRecycleBinService {
    private final ObjectProvider<RecycleBinRecordMapper> recycleBinRecordMapperProvider;

    /**
     * 注入回收站 Mapper，回收站记录必须按租户隔离。
     */
    @Autowired
    public TenantRecycleBinService(ObjectProvider<RecycleBinRecordMapper> recycleBinRecordMapperProvider) {
        this.recycleBinRecordMapperProvider = recycleBinRecordMapperProvider;
    }

    /**
     * 将对象放入回收站，只写回收站记录，不物理删除业务对象。
     */
    public Map<String, Object> moveToRecycleBin(Long tenantId, Long actorUserId, String objectType,
                                                Long objectId, String snapshotJson) {
        RecycleBinRecord record = new RecycleBinRecord(null, tenantId, objectType, objectId, snapshotJson, actorUserId);
        requireRecycleBinMapper().insert(record);
        return row("objectType", objectType, "objectId", objectId, "status", record.getStatus());
    }

    /**
     * 恢复回收站记录，恢复动作只变更回收站状态，业务对象仍保持原租户归属。
     */
    public Map<String, Object> restore(Long tenantId, Long actorUserId, Long recordId) {
        RecycleBinRecord record = requireRecycleBinMapper().selectOne(new QueryWrapper<RecycleBinRecord>()
                .eq("tenant_id", tenantId)
                .eq("id", recordId)
                .eq("status", "deleted"));
        if (record == null) {
            throw new IllegalArgumentException("回收站记录不存在或已恢复");
        }
        record.markRestored(actorUserId);
        requireRecycleBinMapper().updateById(record);
        return row("recordId", recordId, "status", record.getStatus(), "objectType", record.getObjectType(),
                "objectId", record.getObjectId());
    }

    private RecycleBinRecordMapper requireRecycleBinMapper() {
        RecycleBinRecordMapper mapper = recycleBinRecordMapperProvider == null ? null : recycleBinRecordMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("回收站组件不可用");
        }
        return mapper;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
