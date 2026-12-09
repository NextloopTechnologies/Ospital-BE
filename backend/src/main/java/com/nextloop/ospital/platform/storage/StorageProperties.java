package com.nextloop.ospital.platform.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * File storage settings. Placeholders until AWS exists: the default provider is NONE and nothing in
 * the code reads these values yet (the S3 adapter arrives with the documents module). Names:
 * HMS_STORAGE_PROVIDER, HMS_STORAGE_S3_BUCKET, HMS_STORAGE_S3_ENDPOINT, HMS_STORAGE_S3_ACCESS_KEY,
 * HMS_STORAGE_S3_SECRET_KEY, AWS_REGION (docs/configuration.md).
 */
@ConfigurationProperties("hms.storage")
public record StorageProperties(Provider provider, S3 s3) {
  public enum Provider {
    NONE,
    LOCAL,
    S3
  }

  public record S3(
      String bucket, String region, String endpoint, String accessKey, String secretKey) {}

  public StorageProperties {
    provider = provider == null ? Provider.NONE : provider;
    s3 = s3 == null ? new S3(null, null, null, null, null) : s3;
    if (provider == Provider.S3 && (s3.bucket() == null || s3.bucket().isBlank())) {
      throw new IllegalStateException(
          "hms.storage.s3.bucket (HMS_STORAGE_S3_BUCKET) is required when provider is S3");
    }
  }
}
