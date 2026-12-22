package com.fitness.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Jackson 配置：兼容前端常见的 yyyy-MM-dd 日期与 ISO 时间格式。
 * 全局 date-format 会影响 Date 反序列化，这里提供灵活解析，避免接口因日期格式 400。
 */
@Configuration
public class JacksonConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer flexibleDateCustomizer() {
        return builder -> {
            SimpleModule module = new SimpleModule();
            module.addDeserializer(Date.class, new FlexibleDateDeserializer());
            builder.modules(module);
        };
    }

    public static class FlexibleDateDeserializer extends JsonDeserializer<Date> {
        private static final String[] PATTERNS = {
                "yyyy-MM-dd",
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss"
        };

        @Override
        public Date deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            String text = p.getText();
            if (text == null || text.trim().isEmpty()) {
                return null;
            }
            text = text.trim();
            for (String pattern : PATTERNS) {
                try {
                    SimpleDateFormat sdf = new SimpleDateFormat(pattern);
                    sdf.setLenient(false);
                    return sdf.parse(text);
                } catch (Exception ignored) {
                    // try next pattern
                }
            }
            try {
                return Date.from(java.time.Instant.parse(text));
            } catch (Exception ignored) {
                // fall through
            }
            return (Date) ctxt.handleWeirdStringValue(Date.class, text, "无法解析日期: " + text);
        }
    }
}
