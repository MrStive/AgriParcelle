package cm.domeni.agriparcelle.config;

import cm.domeni.agriparcelle.api.filter.IdempotencyStore;
import cm.domeni.agriparcelle.api.filter.InMemoryIdempotencyStore;
import cm.domeni.agriparcelle.api.filter.RedisIdempotencyStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration
public class IdempotencyConfig {

  @Bean
  public IdempotencyStore idempotencyStore(
      ObjectProvider<StringRedisTemplate> redisTemplateProvider,
      @Value("${spring.data.redis.host:}") String redisHost) {
    StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
    if (redisTemplate != null && !redisHost.isBlank()) {
      return new RedisIdempotencyStore(redisTemplate);
    }
    return new InMemoryIdempotencyStore();
  }
}
