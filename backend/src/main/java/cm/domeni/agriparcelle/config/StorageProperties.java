package cm.domeni.agriparcelle.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "agriparcelle.storage")
public record StorageProperties(
    boolean enabled,
    String endpoint,
    String region,
    String accessKey,
    String secretKey,
    String bucket) {}
