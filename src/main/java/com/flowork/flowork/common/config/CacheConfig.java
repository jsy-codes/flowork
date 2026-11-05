package com.flowork.flowork.common.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;
@Slf4j
@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory factory) {
        RedisCacheConfiguration config = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(10))
                .serializeKeysWith(                          // keySerializationPair ---> serializeKeysWith
                        RedisSerializationContext.SerializationPair
                                .fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(                        // valueSerializationPair => serializeValuesWith
                        RedisSerializationContext.SerializationPair
                                        .fromSerializer(RedisSerializer.json())); // GenericJackson2Json 대신

        return RedisCacheManager.builder(factory)
                .cacheDefaults(config)
                .build();
    }
    //redis 장애 시 집계 오류 -> DB fallback
    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            public void handleCacheGetError(RuntimeException e, Cache c, Object k) {
                log.warn("캐시 조회 실패, DB로 대체 - {}::{}", c.getName(), k);
            }
            public void handleCachePutError(RuntimeException e, Cache c, Object k, Object v) {
                log.warn("캐시 저장 실패 - {}::{}", c.getName(), k);
            }
            public void handleCacheEvictError(RuntimeException e, Cache c, Object k) {
                log.warn("캐시 삭제 실패 - {}::{}", c.getName(), k);
            }
            public void handleCacheClearError(RuntimeException e, Cache c) {
                log.warn("캐시 초기화 실패 - {}", c.getName());
            }
        };
    }
}