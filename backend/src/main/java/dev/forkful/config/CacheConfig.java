package dev.forkful.config;

import dev.forkful.restaurant.RestaurantDtos.RestaurantDetail;
import dev.forkful.restaurant.RestaurantService;
import java.time.Duration;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import tools.jackson.databind.json.JsonMapper;

@Configuration
class CacheConfig {
    /** Cached values are stored as JSON (readable in redis-cli), typed per cache. */
    @Bean
    RedisCacheManagerBuilderCustomizer redisCaches(JsonMapper mapper) {
        var detail = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(10))
                .prefixCacheNameWith("forkful:")
                .serializeValuesWith(SerializationPair.fromSerializer(
                        new JacksonJsonRedisSerializer<>(mapper, RestaurantDetail.class)));
        return builder -> builder.withCacheConfiguration(RestaurantService.DETAIL_CACHE, detail);
    }
}
