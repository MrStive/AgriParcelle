package cm.domeni.agriparcelle.support;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

/** One Redis container shared by every integration test class in the JVM. */
public final class RedisContainer {
  public static final GenericContainer<?> INSTANCE =
      new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

  static {
    INSTANCE.start();
  }

  private RedisContainer() {}
}
