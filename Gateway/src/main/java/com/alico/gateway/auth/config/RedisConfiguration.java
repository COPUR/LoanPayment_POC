package com.alico.gateway.auth.config;

import com.alico.gateway.auth.JwtTokenService.TokenRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;

/**
 * Configuration for Redis connection and templates
 */
@Configuration
public class RedisConfiguration {

    @Value("${spring.data.redis.host:${spring.redis.host:}}")
    private String redisHost;

    @Value("${spring.data.redis.port:${spring.redis.port}}")
    private int redisPort;

    @Value("${spring.data.redis.password:${spring.redis.password:}}")
    private String redisPassword;
    
    @Value("${spring.redis.timeout:2000}")
    private int redisTimeout;
    
    /**
     * Configure shared Lettuce Redis connection factory (supports both reactive and synchronous templates)
     */
    @Bean
    @Primary
    public LettuceConnectionFactory redisConnectionFactory() {
        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration();
        config.setHostName(redisHost);
        config.setPort(redisPort);
        
        if (!redisPassword.isEmpty()) {
            config.setPassword(redisPassword);
        }
        
        LettuceClientConfiguration clientConfig = LettuceClientConfiguration.builder()
                .commandTimeout(Duration.ofMillis(redisTimeout))
                .build();
        
        return new LettuceConnectionFactory(config, clientConfig);
    }
    
    /**
     * Configure reactive Redis template for string keys and TokenRecord values
     */
    @Bean
    public ReactiveRedisTemplate<String, TokenRecord> reactiveRedisTokenTemplate(
            ReactiveRedisConnectionFactory factory) {
        
        JacksonJsonRedisSerializer<TokenRecord> serializer =
                new JacksonJsonRedisSerializer<>(TokenRecord.class);
        
        RedisSerializationContext<String, TokenRecord> serializationContext =
                RedisSerializationContext.<String, TokenRecord>newSerializationContext(new StringRedisSerializer())
                        .value(serializer)
                        .build();
        
        return new ReactiveRedisTemplate<>(factory, serializationContext);
    }
    
    /**
     * Configure Redis template for string keys and token record values
     */
    @Bean
    public RedisTemplate<String, TokenRecord> redisTokenTemplate(
            RedisConnectionFactory factory) {
        
        RedisTemplate<String, TokenRecord> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);
        
        template.setKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(GenericJacksonJsonRedisSerializer.builder().build());
        
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setHashValueSerializer(GenericJacksonJsonRedisSerializer.builder().build());
        
        template.afterPropertiesSet();
        
        return template;
    }
    
    /**
     * Configure reactive Redis template for string keys and object values
     */
    @Bean
    public ReactiveRedisTemplate<String, Object> reactiveRedisObjectTemplate(
            ReactiveRedisConnectionFactory factory) {
        
        RedisSerializationContext<String, Object> serializationContext =
                RedisSerializationContext.<String, Object>newSerializationContext(new StringRedisSerializer())
                        .value(GenericJacksonJsonRedisSerializer.builder().build())
                        .build();
        
        return new ReactiveRedisTemplate<>(factory, serializationContext);
    }
    
    /**
     * Configure reactive Redis template for string keys and long values
     */
    @Bean
    public ReactiveRedisTemplate<String, Long> reactiveLongRedisTemplate(
            ReactiveRedisConnectionFactory factory) {
        
        RedisSerializationContext<String, Long> serializationContext =
                RedisSerializationContext.<String, Long>newSerializationContext(new StringRedisSerializer())
                        .value(new JacksonJsonRedisSerializer<>(Long.class))
                        .build();
        
        return new ReactiveRedisTemplate<>(factory, serializationContext);
    }
}