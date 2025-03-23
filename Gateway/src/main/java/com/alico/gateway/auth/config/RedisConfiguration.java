package com.alico.gateway.auth.config;

import com.alico.gateway.auth.JwtTokenService.TokenRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;

/**
 * Configuration for Redis connection and templates
 */
@Configuration
public class RedisConfiguration {

    @Value("${spring.redis.host:localhost}")
    private String redisHost;
    
    @Value("${spring.redis.port:6379}")
    private int redisPort;
    
    @Value("${spring.redis.password:}")
    private String redisPassword;
    
    @Value("${spring.redis.timeout:2000}")
    private int redisTimeout;
    
    /**
     * Configure Redis connection factory with proper timeout
     */
    @Bean
    public ReactiveRedisConnectionFactory reactiveRedisConnectionFactory() {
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
     * Configure Redis connection factory for synchronous operations
     */
    @Bean
    public RedisConnectionFactory redisConnectionFactory() {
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
        
        Jackson2JsonRedisSerializer<TokenRecord> serializer = 
                new Jackson2JsonRedisSerializer<>(TokenRecord.class);
        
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
        template.setValueSerializer(new GenericJackson2JsonRedisSerializer());
        
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setHashValueSerializer(new GenericJackson2JsonRedisSerializer());
        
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
                        .value(new GenericJackson2JsonRedisSerializer())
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
                        .value(new Jackson2JsonRedisSerializer<>(Long.class))
                        .build();
        
        return new ReactiveRedisTemplate<>(factory, serializationContext);
    }
}