package cm.domeni.agriparcelle.config;

import cm.domeni.agriparcelle.domain.storage.ObjectStorage;
import cm.domeni.agriparcelle.infrastructure.storage.S3ObjectStorage;
import java.net.URI;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

@Configuration
@EnableConfigurationProperties(StorageProperties.class)
@ConditionalOnExpression(
    "${agriparcelle.storage.enabled:true}"
        + " && !'${agriparcelle.storage.endpoint:}'.isBlank()"
        + " && !'${agriparcelle.storage.secret-key:}'.isBlank()")
public class StorageConfig {

  @Bean
  @ConditionalOnMissingBean
  public S3Client s3Client(StorageProperties properties) {
    return S3Client.builder()
        .endpointOverride(URI.create(properties.endpoint()))
        .region(Region.of(properties.region()))
        .credentialsProvider(
            StaticCredentialsProvider.create(
                AwsBasicCredentials.create(properties.accessKey(), properties.secretKey())))
        .httpClientBuilder(UrlConnectionHttpClient.builder())
        .forcePathStyle(true)
        .build();
  }

  @Bean
  @ConditionalOnMissingBean
  public ObjectStorage objectStorage(S3Client s3Client, StorageProperties properties) {
    return new S3ObjectStorage(s3Client, properties.bucket());
  }
}
