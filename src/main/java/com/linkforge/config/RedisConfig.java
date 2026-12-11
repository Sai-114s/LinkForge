package com.linkforge.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.linkforge.dto.CachedUrl;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * Redis client serialization configuration supporting Java time types and Upstash rediss:// TLS URLs.
 */
@Configuration
public class RedisConfig {

    /**
     * Maps {@code REDIS_URL} (for example Upstash {@code rediss://default:password@host:6379})
     * onto {@link RedisProperties} when present, and normalizes blank URLs to {@code null}
     * so standalone {@code REDIS_HOST}/{@code REDIS_PORT}/{@code REDIS_SSL} settings continue working.
     */
    @Bean
    public static BeanPostProcessor redisUrlPropertiesPostProcessor(Environment environment) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
                if (bean instanceof RedisProperties redisProperties) {
                    String redisUrl = environment.getProperty("REDIS_URL");
                    if (redisUrl != null && !redisUrl.isBlank()) {
                        redisProperties.setUrl(redisUrl.trim());
                    } else if (redisProperties.getUrl() != null && redisProperties.getUrl().isBlank()) {
                        redisProperties.setUrl(null);
                    }
                }
                return bean;
            }
        };
    }

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);

        ObjectMapper mapper = createRedisObjectMapper();
        StringRedisSerializer keySerializer = new StringRedisSerializer();
        GenericJackson2JsonRedisSerializer valueSerializer = new GenericJackson2JsonRedisSerializer(mapper);

        template.setKeySerializer(keySerializer);
        template.setHashKeySerializer(keySerializer);
        template.setValueSerializer(valueSerializer);
        template.setHashValueSerializer(valueSerializer);
        template.afterPropertiesSet();

        return template;
    }

    @Bean
    public RedisTemplate<String, CachedUrl> cachedUrlRedisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, CachedUrl> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);

        ObjectMapper mapper = createRedisObjectMapper();
        StringRedisSerializer keySerializer = new StringRedisSerializer();
        Jackson2JsonRedisSerializer<CachedUrl> valueSerializer =
                new Jackson2JsonRedisSerializer<>(mapper, CachedUrl.class);

        template.setKeySerializer(keySerializer);
        template.setHashKeySerializer(keySerializer);
        template.setValueSerializer(valueSerializer);
        template.setHashValueSerializer(valueSerializer);
        template.afterPropertiesSet();

        return template;
    }

    private ObjectMapper createRedisObjectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        return mapper;
    }
}
