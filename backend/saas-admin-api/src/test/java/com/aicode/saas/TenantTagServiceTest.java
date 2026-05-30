package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ObjectTagMapper;
import com.aicode.saas.module.crm.mapper.TagMapper;
import com.aicode.saas.module.crm.model.ObjectTag;
import com.aicode.saas.module.crm.model.Tag;
import com.aicode.saas.service.TenantTagService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户标签服务测试，验证标签维护、打标和按标签筛选都限定在当前租户。
 */
class TenantTagServiceTest {

    /**
     * 验证创建标签时会按租户校验名称唯一，并保存标签颜色。
     */
    @Test
    void shouldCreateTagWithTenantUniqueName() {
        TagMapper tagMapper = mock(TagMapper.class);
        ObjectTagMapper objectTagMapper = mock(ObjectTagMapper.class);
        when(tagMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        TenantTagService service = new TenantTagService(provider(tagMapper), provider(objectTagMapper));

        Map<String, Object> result = service.createTag(88L, map("tagName", "重点客户", "color", "#f97316"));

        assertEquals(88L, result.get("tenantId"));
        assertEquals("重点客户", result.get("tagName"));
        ArgumentCaptor<Tag> captor = ArgumentCaptor.forClass(Tag.class);
        verify(tagMapper).insert(captor.capture());
        assertEquals("#f97316", captor.getValue().getColor());
    }

    /**
     * 验证同一租户内已有启用标签时拒绝重复名称。
     */
    @Test
    void shouldRejectDuplicatedTagNameInTenant() {
        TagMapper tagMapper = mock(TagMapper.class);
        ObjectTagMapper objectTagMapper = mock(ObjectTagMapper.class);
        when(tagMapper.selectCount(any(QueryWrapper.class))).thenReturn(1L);
        TenantTagService service = new TenantTagService(provider(tagMapper), provider(objectTagMapper));

        assertThrows(IllegalArgumentException.class,
                () -> service.createTag(88L, map("tagName", "重点客户")));
    }

    /**
     * 验证客户、线索和商机均可绑定多个有效标签，重复关系不会重复插入。
     */
    @Test
    void shouldBindMultipleTagsToCrmObject() {
        TagMapper tagMapper = mock(TagMapper.class);
        ObjectTagMapper objectTagMapper = mock(ObjectTagMapper.class);
        when(tagMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Tag(1L, 88L, "重点", "#f97316"),
                new Tag(2L, 88L, "复购", "#22c55e"));
        when(objectTagMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L, 0L);
        TenantTagService service = new TenantTagService(provider(tagMapper), provider(objectTagMapper));

        Map<String, Object> result = service.bindObjectTags(88L, 20L, "customer", 301L, Arrays.asList(1L, 2L));

        assertEquals(2, result.get("boundCount"));
        ArgumentCaptor<ObjectTag> captor = ArgumentCaptor.forClass(ObjectTag.class);
        verify(objectTagMapper, org.mockito.Mockito.times(2)).insert(captor.capture());
        assertEquals("customer", captor.getAllValues().get(0).getObjectType());
        assertEquals(301L, captor.getAllValues().get(0).getObjectId());
    }

    /**
     * 验证按标签筛选时只返回当前租户、当前对象类型下的业务对象 ID。
     */
    @Test
    void shouldReturnObjectIdsByTenantObjectTypeAndTag() {
        TagMapper tagMapper = mock(TagMapper.class);
        ObjectTagMapper objectTagMapper = mock(ObjectTagMapper.class);
        when(objectTagMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new ObjectTag(1L, 88L, "lead", 301L, 9L, 20L),
                new ObjectTag(2L, 89L, "lead", 401L, 9L, 20L),
                new ObjectTag(3L, 88L, "customer", 501L, 9L, 20L)
        ));
        TenantTagService service = new TenantTagService(provider(tagMapper), provider(objectTagMapper));

        List<Long> objectIds = service.objectIdsByTag(88L, "lead", 9L);

        assertEquals(Arrays.asList(301L), objectIds);
    }

    /**
     * 验证删除标签只软删除标签状态，不触碰业务对象和对象标签关系。
     */
    @Test
    void shouldSoftDeleteTagOnly() {
        TagMapper tagMapper = mock(TagMapper.class);
        ObjectTagMapper objectTagMapper = mock(ObjectTagMapper.class);
        when(tagMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Tag(9L, 88L, "重点", "#f97316"));
        TenantTagService service = new TenantTagService(provider(tagMapper), provider(objectTagMapper));

        Map<String, Object> result = service.deleteTag(88L, 9L);

        assertEquals(true, result.get("deleted"));
        ArgumentCaptor<Tag> captor = ArgumentCaptor.forClass(Tag.class);
        verify(tagMapper).updateById(captor.capture());
        assertEquals("deleted", captor.getValue().getStatus());
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
