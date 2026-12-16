package cm.domeni.agriparcelle.api.filter;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * In-memory fallback {@link IdempotencyStore} used when Redis is disabled or not configured (e.g.,
 * single-instance Render free tier). Bounds map size by pruning expired entries above 10,000 keys.
 */
public class InMemoryIdempotencyStore implements IdempotencyStore {

  private static final Logger LOGGER = LoggerFactory.getLogger(InMemoryIdempotencyStore.class);
  private static final int MAX_ENTRIES_BEFORE_PRUNE = 10_000;

  private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();
  private final ConcurrentHashMap<String, Instant> locks = new ConcurrentHashMap<>();
  private final Clock clock;

  public InMemoryIdempotencyStore() {
    this(Clock.systemUTC());
    LOGGER.info("Redis is not configured; using in-memory idempotency fallback store");
  }

  InMemoryIdempotencyStore(Clock clock) {
    this.clock = clock;
  }

  @Override
  public @Nullable String get(String key) {
    CacheEntry entry = cache.get(key);
    if (entry == null) {
      return null;
    }
    if (!entry.expiresAt().isAfter(clock.instant())) {
      cache.remove(key, entry);
      return null;
    }
    return entry.value();
  }

  @Override
  public boolean tryAcquireLock(String lockKey, Duration ttl) {
    Instant now = clock.instant();
    Instant expiresAt = now.plus(ttl);
    AtomicBoolean acquired = new AtomicBoolean(false);
    locks.compute(
        lockKey,
        (k, existingExpiry) -> {
          if (existingExpiry == null || !existingExpiry.isAfter(now)) {
            acquired.set(true);
            return expiresAt;
          }
          return existingExpiry;
        });
    return acquired.get();
  }

  @Override
  public void put(String key, String value, Duration ttl) {
    Instant now = clock.instant();
    if (cache.size() >= MAX_ENTRIES_BEFORE_PRUNE) {
      pruneExpired(now);
    }
    cache.put(key, new CacheEntry(value, now.plus(ttl)));
  }

  @Override
  public void releaseLock(String lockKey) {
    locks.remove(lockKey);
  }

  private void pruneExpired(Instant now) {
    cache.entrySet().removeIf(entry -> !entry.getValue().expiresAt().isAfter(now));
    locks.entrySet().removeIf(entry -> !entry.getValue().isAfter(now));
  }

  private record CacheEntry(String value, Instant expiresAt) {}
}
