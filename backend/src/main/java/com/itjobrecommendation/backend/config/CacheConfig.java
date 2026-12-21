package com.itjobrecommendation.backend.config;

import java.util.List;

import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

import com.itjobrecommendation.backend.dto.OptionViewDTO;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableCaching
public class CacheConfig {

    @Bean
    RedisCacheManagerBuilderCustomizer optionsCacheCustomizer(
            JsonMapper jsonMapper, RedisConnectionFactory connectionFactory) {
        JavaType optionsType = jsonMapper.getTypeFactory()
                .constructCollectionType(List.class, OptionViewDTO.class);
        JacksonJsonRedisSerializer<List<OptionViewDTO>> serializer =
                new JacksonJsonRedisSerializer<>(jsonMapper, optionsType);

        // Keep Boot's TTL, key prefix and null policy; customize only option values.
        return builder -> builder
                .cacheWriter(RedisCacheWriter.create(connectionFactory, writer -> writer.immediateWrites()))
                .transactionAware()
                .withCacheConfiguration("options", builder.cacheDefaults()
                        .serializeValuesWith(SerializationPair.fromSerializer(serializer)));
    }
}
