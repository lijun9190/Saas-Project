package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ObjectTagMapper;
import com.aicode.saas.module.crm.mapper.TagMapper;
import com.aicode.saas.module.crm.model.ObjectTag;
import com.aicode.saas.module.crm.model.Tag;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户标签服务，负责标签维护、业务对象打标和标签筛选辅助查询。
 */
@Service
public class TenantTagService {
    private final ObjectProvider<TagMapper> tagMapperProvider;
    private final ObjectProvider<ObjectTagMapper> objectTagMapperProvider;

    /**
     * 注入标签相关 Mapper，标签和对象关系都必须按租户隔离。
     */
    @Autowired
    public TenantTagService(ObjectProvider<TagMapper> tagMapperProvider,
                            ObjectProvider<ObjectTagMapper> objectTagMapperProvider) {
        this.tagMapperProvider = tagMapperProvider;
        this.objectTagMapperProvider = objectTagMapperProvider;
    }

    /**
     * 创建租户标签，标签名称在当前租户内唯一。
     */
    public Map<String, Object> createTag(Long tenantId, Map<String, Object> body) {
        String tagName = requiredString(body.get("tagName"), "标签名称不能为空");
        String color = optionalString(body.get("color"));
        Long count = requireTagMapper().selectCount(new QueryWrapper<Tag>()
                .eq("tenant_id", tenantId)
                .eq("tag_name", tagName)
                .eq("status", "active"));
        if (count != null && count > 0) {
            throw new IllegalArgumentException("标签名称已存在");
        }
        Tag tag = new Tag(null, tenantId, tagName, color);
        requireTagMapper().insert(tag);
        return tagRow(tag);
    }

    /**
     * 给客户、线索或商机绑定多个标签，重复绑定由唯一索引和查询前置判断共同规避。
     */
    public Map<String, Object> bindObjectTags(Long tenantId, Long actorUserId, String objectType,
                                              Long objectId, List<Long> tagIds) {
        String normalizedType = normalizeObjectType(objectType);
        int boundCount = 0;
        for (Long tagId : tagIds == null ? new ArrayList<Long>() : tagIds) {
            Tag tag = requireTagMapper().selectOne(new QueryWrapper<Tag>()
                    .eq("tenant_id", tenantId)
                    .eq("id", tagId)
                    .eq("status", "active"));
            if (tag == null) {
                throw new IllegalArgumentException("标签不存在或已删除");
            }
            Long existing = requireObjectTagMapper().selectCount(new QueryWrapper<ObjectTag>()
                    .eq("tenant_id", tenantId)
                    .eq("object_type", normalizedType)
                    .eq("object_id", objectId)
                    .eq("tag_id", tagId));
            if (existing != null && existing > 0) {
                continue;
            }
            requireObjectTagMapper().insert(new ObjectTag(null, tenantId, normalizedType, objectId, tagId, actorUserId));
            boundCount++;
        }
        return row("boundCount", boundCount);
    }

    /**
     * 按标签查询对象 ID，客户和线索列表可复用该结果追加业务对象筛选。
     */
    public List<Long> objectIdsByTag(Long tenantId, String objectType, Long tagId) {
        String normalizedType = normalizeObjectType(objectType);
        List<ObjectTag> rows = requireObjectTagMapper().selectList(new QueryWrapper<ObjectTag>()
                .eq("tenant_id", tenantId)
                .eq("object_type", normalizedType)
                .eq("tag_id", tagId));
        List<Long> objectIds = new ArrayList<>();
        if (rows != null) {
            for (ObjectTag row : rows) {
                if (row != null && tenantId.equals(row.getTenantId()) && normalizedType.equals(row.getObjectType())) {
                    objectIds.add(row.getObjectId());
                }
            }
        }
        return objectIds;
    }

    /**
     * 软删除租户标签，仅改变标签状态，不删除客户、线索或商机等业务对象。
     */
    public Map<String, Object> deleteTag(Long tenantId, Long tagId) {
        Tag tag = requireTagMapper().selectOne(new QueryWrapper<Tag>()
                .eq("tenant_id", tenantId)
                .eq("id", tagId)
                .eq("status", "active"));
        if (tag == null) {
            throw new IllegalArgumentException("标签不存在或已删除");
        }
        tag.markDeleted();
        requireTagMapper().updateById(tag);
        return row("deleted", true, "tagId", tagId);
    }

    private Map<String, Object> tagRow(Tag tag) {
        return row("id", tag.getId(), "tenantId", tag.getTenantId(), "tagName", tag.getTagName(),
                "color", tag.getColor(), "status", tag.getStatus());
    }

    private String normalizeObjectType(String value) {
        if ("customer".equals(value) || "lead".equals(value) || "opportunity".equals(value)) {
            return value;
        }
        throw new IllegalArgumentException("对象类型只能是 customer、lead 或 opportunity");
    }

    private String requiredString(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    private TagMapper requireTagMapper() {
        TagMapper mapper = tagMapperProvider == null ? null : tagMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("标签组件不可用");
        }
        return mapper;
    }

    private ObjectTagMapper requireObjectTagMapper() {
        ObjectTagMapper mapper = objectTagMapperProvider == null ? null : objectTagMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("对象标签组件不可用");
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
