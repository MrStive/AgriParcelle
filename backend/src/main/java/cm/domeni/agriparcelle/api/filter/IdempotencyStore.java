package cm.domeni.agriparcelle.api.filter;

import java.time.Duration;
import org.jspecify.annotations.Nullable;

/** Storage abstraction for idempotency response caching and short-lived request locking. */
public interface IdempotencyStore {

  @Nullable String get(String key);

  boolean tryAcquireLock(String lockKey, Duration ttl);

  void put(String key, String value, Duration ttl);

  void releaseLock(String lockKey);
}
