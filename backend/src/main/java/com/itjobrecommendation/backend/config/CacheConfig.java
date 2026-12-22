package com.itjobrecommendation.backend.config;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.cache.autoconfigure.CacheProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.BatchStrategies;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

import com.itjobrecommendation.backend.cache.FailOpenCacheManager;
import com.itjobrecommendation.backend.dto.CompanyComparisonSnapshot;
import com.itjobrecommendation.backend.dto.DashboardStatsDTO;
import com.itjobrecommendation.backend.dto.MarketAnalyticsDTO;
import com.itjobrecommendation.backend.dto.MatchRankingSnapshot;
import com.itjobrecommendation.backend.dto.OptionViewDTO;
import com.itjobrecommendation.backend.dto.QualificationViewDTO;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableCaching
@EnableConfigurationProperties(CacheProperties.class)
public class CacheConfig {

    @Bean
    CacheManager cacheManager(JsonMapper jsonMapper, RedisConnectionFactory connectionFactory,
            CacheProperties properties, @Value("${app.cache.retry-delay:5s}") Duration retryDelay,
            @Value("${app.cache.market-analytics-ttl:5m}") Duration analyticsTtl,
            @Value("${app.cache.dashboard-ttl:1m}") Duration dashboardTtl,
            @Value("${app.cache.company-comparison-ttl:30m}") Duration comparisonTtl,
            @Value("${app.cache.matching-ttl:2m}") Duration matchingTtl) {
        if (analyticsTtl.isZero() || analyticsTtl.isNegative()) {
            throw new IllegalArgumentException("Market analytics cache TTL must be positive");
        }
        if (dashboardTtl.isZero() || dashboardTtl.isNegative()) {
            throw new IllegalArgumentException("Dashboard cache TTL must be positive");
        }
        if (comparisonTtl.isZero() || comparisonTtl.isNegative()) {
            throw new IllegalArgumentException("Company comparison cache TTL must be positive");
        }
        if (matchingTtl.isZero() || matchingTtl.isNegative()) {
            throw new IllegalArgumentException("Matching cache TTL must be positive");
        }
        JavaType optionsType = jsonMapper.getTypeFactory()
                .constructCollectionType(List.class, OptionViewDTO.class);
        JacksonJsonRedisSerializer<List<OptionViewDTO>> serializer =
                new JacksonJsonRedisSerializer<>(jsonMapper, optionsType);
        var analyticsSerializer = new JacksonJsonRedisSerializer<>(jsonMapper, MarketAnalyticsDTO.class);
        var dashboardSerializer = new JacksonJsonRedisSerializer<>(jsonMapper, DashboardStatsDTO.class);
        var comparisonSerializer = new JacksonJsonRedisSerializer<>(jsonMapper, CompanyComparisonSnapshot.class);
        var qualificationType = jsonMapper.getTypeFactory()
                .constructCollectionType(List.class, QualificationViewDTO.class);
        var qualificationSerializer = new JacksonJsonRedisSerializer<List<QualificationViewDTO>>(jsonMapper, qualificationType);
        var matchingSerializer = new JacksonJsonRedisSerializer<>(jsonMapper, MatchRankingSnapshot.class);

        CacheProperties.Redis settings = properties.getRedis();
        if (!settings.isUseKeyPrefix()) {
            throw new IllegalStateException("Redis cache recovery requires spring.cache.redis.use-key-prefix=true");
        }
        RedisCacheConfiguration defaults = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(settings.getTimeToLive() == null ? Duration.ofHours(1) : settings.getTimeToLive());
        if (settings.getKeyPrefix() != null) {
            defaults = defaults.prefixCacheNameWith(settings.getKeyPrefix());
        }
        if (!settings.isCacheNullValues()) {
            defaults = defaults.disableCachingNullValues();
        }

        var writer = RedisCacheWriter.create(connectionFactory,
                configurer -> configurer.immediateWrites().batchStrategy(BatchStrategies.scan(1000)));
        var builder = RedisCacheManager.builder(writer).cacheDefaults(defaults)
                .initialCacheNames(new HashSet<>(properties.getCacheNames()))
                .withCacheConfiguration("options", defaults
                        .serializeValuesWith(SerializationPair.fromSerializer(serializer)))
                .withCacheConfiguration("market-analytics", defaults.entryTtl(analyticsTtl)
                        .serializeValuesWith(SerializationPair.fromSerializer(analyticsSerializer)))
                .withCacheConfiguration("dashboard", defaults.entryTtl(dashboardTtl)
                        .serializeValuesWith(SerializationPair.fromSerializer(dashboardSerializer)))
                .withCacheConfiguration("company-comparison", defaults.entryTtl(comparisonTtl)
                        .serializeValuesWith(SerializationPair.fromSerializer(comparisonSerializer)))
                .withCacheConfiguration("qualifications", defaults
                        .serializeValuesWith(SerializationPair.fromSerializer(qualificationSerializer)))
                .withCacheConfiguration("matching", defaults.entryTtl(matchingTtl)
                        .serializeValuesWith(SerializationPair.fromSerializer(matchingSerializer)));
        if (settings.isEnableStatistics()) {
            builder.enableStatistics();
        }
        RedisCacheManager redis = builder.build();
        redis.afterPropertiesSet();

        // The fail-open layer must run inside the transaction decorator so that
        // it also catches Redis failures in deferred after-commit operations.
        return new FailOpenCacheManager(redis, retryDelay);
    }
}
