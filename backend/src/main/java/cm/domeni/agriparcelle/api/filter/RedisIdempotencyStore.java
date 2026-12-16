package cm.domeni.agriparcelle.api.filter;

import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.data.redis.core.StringRedisTemplate;

public class RedisIdempotencyStore implements IdempotencyStore {

  private final StringRedisTemplate redisTemplate;

  public RedisIdempotencyStore(StringRedisTemplate redisTemplate) {
    this.redisTemplate = redisTemplate;
  }

  @Override
  public @Nullable String get(String key) {
    return redisTemplate.opsForValue().get(key);
  }

  @Override
  public boolean tryAcquireLock(String lockKey, Duration ttl) {
    return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(lockKey, "1", ttl));
  }

  @Override
  public void put(String key, String value, Duration ttl) {
    redisTemplate.opsForValue().set(key, value, ttl);
  }

  @Override
  public void releaseLock(String lockKey) {
    redisTemplate.delete(lockKey);
  }
}
