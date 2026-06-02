package com.aicode.saas;

import com.aicode.saas.common.config.JacksonLongIdConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JSON 长整型编号序列化测试，避免雪花 ID 在浏览器中被 Number 精度截断。
 */
class JacksonLongIdSerializationTest {

    /**
     * 验证 API 输出的 Long 编号会序列化为字符串，前端路由和操作按钮可保留完整 ID。
     */
    @Test
    void shouldSerializeLongIdsAsStringForBrowserSafety() throws Exception {
        Jackson2ObjectMapperBuilder builder = Jackson2ObjectMapperBuilder.json();
        Jackson2ObjectMapperBuilderCustomizer customizer = new JacksonLongIdConfig().longIdToStringCustomizer();
        customizer.customize(builder);
        ObjectMapper mapper = builder.build();
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", 2057907669118898177L);

        String json = mapper.writeValueAsString(row);

        assertTrue(json.contains("\"id\":\"2057907669118898177\""));
    }
}
