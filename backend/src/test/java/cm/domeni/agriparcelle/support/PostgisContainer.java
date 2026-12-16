package cm.domeni.agriparcelle.support;

import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** One PostGIS container shared by every integration test class in the JVM. */
public final class PostgisContainer {
  public static final PostgreSQLContainer<?> INSTANCE =
      new PostgreSQLContainer<>(
              DockerImageName.parse("postgis/postgis:16-3.4-alpine")
                  .asCompatibleSubstituteFor("postgres"))
          .withDatabaseName("agriparcelle")
          .withUsername("agriparcelle")
          .withPassword("agriparcelle");

  static {
    INSTANCE.start();
  }

  private PostgisContainer() {}
}
