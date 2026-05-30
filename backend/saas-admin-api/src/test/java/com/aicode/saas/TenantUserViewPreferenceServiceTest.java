package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.UserViewPreferenceMapper;
import com.aicode.saas.module.crm.model.UserViewPreference;
import com.aicode.saas.service.TenantUserViewPreferenceService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 用户视图偏好服务测试，验证筛选视图和列配置按租户及用户隔离。
 */
class TenantUserViewPreferenceServiceTest {

    /**
     * 验证保存视图偏好时同时保存筛选条件和列配置。
     */
    @Test
    void shouldSaveCurrentUserViewPreference() {
        UserViewPreferenceMapper mapper = mock(UserViewPreferenceMapper.class);
        TenantUserViewPreferenceService service = new TenantUserViewPreferenceService(provider(mapper));

        Map<String, Object> result = service.savePreference(88L, 20L, map(
                "objectType", "customer",
                "viewName", "我的重点客户",
                "filterConfig", "{\"priority\":\"vip\"}",
                "columnConfig", "[\"name\",\"ownerUserId\"]"
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals(20L, result.get("userId"));
        ArgumentCaptor<UserViewPreference> captor = ArgumentCaptor.forClass(UserViewPreference.class);
        verify(mapper).insert(captor.capture());
        assertEquals("{\"priority\":\"vip\"}", captor.getValue().getFilterConfig());
        assertEquals("[\"name\",\"ownerUserId\"]", captor.getValue().getColumnConfig());
    }

    /**
     * 验证查询视图偏好时只返回当前用户自己的配置。
     */
    @Test
    void shouldListOnlyCurrentUserPreferences() {
        UserViewPreferenceMapper mapper = mock(UserViewPreferenceMapper.class);
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new UserViewPreference(1L, 88L, 20L, "lead", "我的线索", "{}", "[]"),
                new UserViewPreference(2L, 88L, 21L, "lead", "他人线索", "{}", "[]"),
                new UserViewPreference(3L, 89L, 20L, "lead", "其他租户", "{}", "[]")
        ));
        TenantUserViewPreferenceService service = new TenantUserViewPreferenceService(provider(mapper));

        List<Map<String, Object>> rows = service.currentUserPreferences(88L, 20L, "lead");

        assertEquals(1, rows.size());
        assertEquals("我的线索", rows.get(0).get("viewName"));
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
