package com.aicode.saas.common.config;

import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * JSON 长整型序列化配置，防止雪花 ID 在浏览器 Number 中发生精度丢失。
 */
@Configuration
public class JacksonLongIdConfig {

    /**
     * 将 Long 和 long 输出为字符串，前端用于路由、按钮操作和接口参数时可保留完整编号。
     */
    @Bean
    public Jackson2ObjectMapperBuilderCustomizer longIdToStringCustomizer() {
        return builder -> builder.serializerByType(Long.class, ToStringSerializer.instance)
                .serializerByType(Long.TYPE, ToStringSerializer.instance);
    }
}
