package cm.domeni.agriparcelle.support;

import java.time.Duration;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

/** One MinIO (S3-compatible) container shared by every integration test class in the JVM. */
public final class MinioContainer {
  public static final String ACCESS_KEY = "agriparcelle";
  public static final String SECRET_KEY = "change-me";
  public static final String BUCKET = "agriparcelle-test";

  public static final GenericContainer<?> INSTANCE =
      new GenericContainer<>(DockerImageName.parse("chainguard/minio:latest"))
          .withEnv("MINIO_ROOT_USER", ACCESS_KEY)
          .withEnv("MINIO_ROOT_PASSWORD", SECRET_KEY)
          .withCommand("server", "/data")
          .withExposedPorts(9000)
          .waitingFor(
              Wait.forHttp("/minio/health/live")
                  .forPort(9000)
                  .withStartupTimeout(Duration.ofSeconds(60)));

  static {
    INSTANCE.start();
  }

  private MinioContainer() {}

  public static String endpoint() {
    return "http://" + INSTANCE.getHost() + ":" + INSTANCE.getMappedPort(9000);
  }
}
