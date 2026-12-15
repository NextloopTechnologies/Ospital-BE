package com.nextloop.ospital.platform.storage.adapter.s3;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of provider {@code s3}: HMS_STORAGE_S3_BUCKET, AWS_REGION, HMS_STORAGE_S3_ENDPOINT (only
 * for S3-compatible services such as MinIO or Cloudflare R2), HMS_STORAGE_S3_ACCESS_KEY and
 * HMS_STORAGE_S3_SECRET_KEY (leave both empty on AWS to use the instance role).
 */
@ConfigurationProperties("hms.storage.s3")
public record S3Properties(
    String bucket, String region, String endpoint, String accessKey, String secretKey) {

  /**
   * Values copied from a NestJS-style .env often carry quotes ("my-bucket"); a properties file
   * keeps them literally and AWS then rejects the bucket or the keys. Surrounding quotes and spaces
   * are removed.
   */
  public S3Properties {
    bucket = clean(bucket);
    region = clean(region);
    endpoint = clean(endpoint);
    accessKey = clean(accessKey);
    secretKey = clean(secretKey);
  }

  private static String clean(String value) {
    if (value == null) {
      return null;
    }
    String v = value.trim();
    if (v.length() >= 2
        && (v.charAt(0) == '"' || v.charAt(0) == '\'')
        && v.charAt(v.length() - 1) == v.charAt(0)) {
      v = v.substring(1, v.length() - 1).trim();
    }
    return v;
  }
}
