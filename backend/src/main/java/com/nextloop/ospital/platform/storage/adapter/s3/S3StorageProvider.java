package com.nextloop.ospital.platform.storage.adapter.s3;

import com.nextloop.ospital.platform.storage.FileStorage;
import com.nextloop.ospital.platform.storage.StorageProvider;
import java.net.URI;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.Delete;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

/** Provider {@code s3}: Amazon S3 or any S3-compatible service (set an endpoint for those). */
@Component
class S3StorageProvider implements StorageProvider {
  private final S3Properties props;

  S3StorageProvider(S3Properties props) {
    this.props = props;
  }

  @Override
  public String id() {
    return "s3";
  }

  @Override
  public FileStorage create() {
    if (props.bucket() == null || props.bucket().isBlank()) {
      throw new IllegalStateException(
          "HMS_STORAGE_S3_BUCKET is required when HMS_STORAGE_PROVIDER is s3");
    }
    if (props.region() == null || props.region().isBlank()) {
      throw new IllegalStateException("AWS_REGION is required when HMS_STORAGE_PROVIDER is s3");
    }
    boolean hasKeys = notBlank(props.accessKey()) && notBlank(props.secretKey());
    if (notBlank(props.accessKey()) != notBlank(props.secretKey())) {
      throw new IllegalStateException(
          "HMS_STORAGE_S3_ACCESS_KEY and HMS_STORAGE_S3_SECRET_KEY must be set together (or both empty)");
    }
    AwsCredentialsProvider credentials =
        hasKeys
            ? StaticCredentialsProvider.create(
                AwsBasicCredentials.create(props.accessKey(), props.secretKey()))
            : DefaultCredentialsProvider.builder().build();
    boolean custom = notBlank(props.endpoint());
    var clientBuilder =
        S3Client.builder().region(Region.of(props.region())).credentialsProvider(credentials);
    var presignerBuilder =
        S3Presigner.builder().region(Region.of(props.region())).credentialsProvider(credentials);
    if (custom) {
      URI endpoint = URI.create(props.endpoint());
      clientBuilder
          .endpointOverride(endpoint)
          .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build());
      presignerBuilder
          .endpointOverride(endpoint)
          .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build());
    }
    return new S3FileStorage(clientBuilder.build(), presignerBuilder.build(), props, custom);
  }

  private static boolean notBlank(String v) {
    return v != null && !v.isBlank();
  }

  private static final class S3FileStorage implements FileStorage {
    private final S3Client client;
    private final S3Presigner presigner;
    private final S3Properties props;
    private final boolean custom;

    S3FileStorage(S3Client client, S3Presigner presigner, S3Properties props, boolean custom) {
      this.client = client;
      this.presigner = presigner;
      this.props = props;
      this.custom = custom;
    }

    @Override
    public void put(String key, byte[] content, String contentType, Map<String, String> metadata) {
      client.putObject(
          PutObjectRequest.builder()
              .bucket(props.bucket())
              .key(key)
              .contentType(contentType)
              .metadata(metadata)
              .build(),
          RequestBody.fromBytes(content));
    }

    @Override
    public Optional<Map<String, String>> metadata(String key) {
      try {
        return Optional.of(
            client
                .headObject(HeadObjectRequest.builder().bucket(props.bucket()).key(key).build())
                .metadata());
      } catch (NoSuchKeyException e) {
        return Optional.empty();
      } catch (S3Exception e) {
        if (e.statusCode() == 404) {
          return Optional.empty();
        }
        throw e;
      }
    }

    @Override
    public void delete(Collection<String> keys) {
      if (keys.isEmpty()) {
        return;
      }
      List<ObjectIdentifier> objects =
          keys.stream().map(k -> ObjectIdentifier.builder().key(k).build()).toList();
      client.deleteObjects(
          DeleteObjectsRequest.builder()
              .bucket(props.bucket())
              .delete(Delete.builder().objects(objects).build())
              .build());
    }

    @Override
    public String downloadUrl(String key, Duration validFor, String downloadName) {
      GetObjectRequest.Builder get = GetObjectRequest.builder().bucket(props.bucket()).key(key);
      if (downloadName != null) {
        get.responseContentDisposition(attachment(downloadName));
      }
      return presigner
          .presignGetObject(
              GetObjectPresignRequest.builder()
                  .signatureDuration(validFor)
                  .getObjectRequest(get.build())
                  .build())
          .url()
          .toString();
    }

    @Override
    public String publicUrl(String key) {
      if (custom) {
        return props.endpoint().replaceAll("/+$", "") + "/" + props.bucket() + "/" + key;
      }
      return "https://" + props.bucket() + ".s3." + props.region() + ".amazonaws.com/" + key;
    }

    /** Content-Disposition that saves the file under the given name (RFC 6266 / 5987). */
    static String attachment(String fileName) {
      String ascii = fileName.replaceAll("[^\\x20-\\x7e]", "_").replaceAll("[\"\\\\]", "_");
      String encoded =
          java.net.URLEncoder.encode(fileName, java.nio.charset.StandardCharsets.UTF_8)
              .replace("+", "%20")
              .replace("*", "%2A");
      return "attachment; filename=\"" + ascii + "\"; filename*=UTF-8''" + encoded;
    }
  }
}
