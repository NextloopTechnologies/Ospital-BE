package com.nextloop.ospital.platform.storage.adapter.s3;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nextloop.ospital.platform.storage.FileStorage;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/** The s3 provider against S3Mock, an S3-compatible server in a container (no AWS needed). */
class S3StorageProviderTests {
  static GenericContainer<?> minio;
  static String endpoint;
  static FileStorage storage;

  @BeforeAll
  static void start() {
    minio =
        new GenericContainer<>("adobe/s3mock:latest")
            .withEnv("COM_ADOBE_TESTING_S3MOCK_STORE_INITIAL_BUCKETS", "ospital-test")
            .withExposedPorts(9090)
            .waitingFor(Wait.forHttp("/").forPort(9090).forStatusCodeMatching(code -> code < 500));
    minio.start();
    endpoint = "http://" + minio.getHost() + ":" + minio.getMappedPort(9090);
    storage =
        new S3StorageProvider(
                new S3Properties(
                    "ospital-test", "ap-south-1", endpoint, "testkey", "testsecret123"))
            .create();
  }

  @AfterAll
  static void stop() {
    minio.stop();
  }

  @Test
  void storesReadsMetadataLinksAndDeletes() throws Exception {
    storage.put(
        "claims/a_1.pdf",
        "hello".getBytes(),
        "application/pdf",
        Map.of("owner-scope", "hospital-1"));

    assertThat(storage.metadata("claims/a_1.pdf"))
        .hasValueSatisfying(m -> assertThat(m).containsEntry("owner-scope", "hospital-1"));
    assertThat(storage.metadata("claims/missing.pdf")).isEmpty();

    String link = storage.downloadUrl("claims/a_1.pdf", Duration.ofMinutes(5), "My Report.pdf");
    HttpResponse<String> response =
        HttpClient.newHttpClient()
            .send(
                HttpRequest.newBuilder(URI.create(link)).build(),
                HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body()).isEqualTo("hello");

    storage.delete(List.of("claims/a_1.pdf"));
    assertThat(storage.metadata("claims/a_1.pdf")).isEmpty();
    assertThat(storage.publicUrl("profiles/p.webp"))
        .isEqualTo(endpoint + "/ospital-test/profiles/p.webp");
  }

  @Test
  void quotesAroundValuesFromAnEnvFileAreIgnored() {
    S3Properties p =
        new S3Properties("\"ospital-mock\"", " ap-south-1 ", "", "'AKIAEXAMPLE'", "\"secret\"");
    assertThat(p.bucket()).isEqualTo("ospital-mock");
    assertThat(p.region()).isEqualTo("ap-south-1");
    assertThat(p.accessKey()).isEqualTo("AKIAEXAMPLE");
    assertThat(p.secretKey()).isEqualTo("secret");
  }

  @Test
  void awsStylePublicUrlWithoutACustomEndpoint() {
    FileStorage aws =
        new S3StorageProvider(new S3Properties("ospital-mock", "ap-south-1", null, "k", "s"))
            .create();
    assertThat(aws.publicUrl("profiles/p.webp"))
        .isEqualTo("https://ospital-mock.s3.ap-south-1.amazonaws.com/profiles/p.webp");
  }

  @Test
  void missingSettingsStopStartUpWithAClearMessage() {
    assertThatThrownBy(
            () ->
                new S3StorageProvider(new S3Properties("", "ap-south-1", null, null, null))
                    .create())
        .hasMessageContaining("HMS_STORAGE_S3_BUCKET");
    assertThatThrownBy(
            () -> new S3StorageProvider(new S3Properties("b", "", null, null, null)).create())
        .hasMessageContaining("AWS_REGION");
    assertThatThrownBy(
            () ->
                new S3StorageProvider(new S3Properties("b", "ap-south-1", null, "only-key", null))
                    .create())
        .hasMessageContaining("together");
  }
}
