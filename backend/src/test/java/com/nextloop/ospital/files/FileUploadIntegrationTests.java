package com.nextloop.ospital.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nextloop.ospital.FakeFileStorage;
import com.nextloop.ospital.TestcontainersConfig;
import com.nextloop.ospital.platform.storage.FileStorage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

/** Upload rules of docs/migration/inventory.md routes 35 and 36 and PoC recordings 054 to 069. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, FileUploadIntegrationTests.Storage.class})
class FileUploadIntegrationTests {
  static final String PW = "secret1";
  static final FakeFileStorage STORAGE = new FakeFileStorage();

  @TestConfiguration
  static class Storage {
    @Bean
    @Primary
    FileStorage storage() {
      return STORAGE;
    }
  }

  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired TransactionTemplate tx;
  UUID hospital;

  @BeforeEach
  void seed() {
    STORAGE.files.clear();
    jdbc.sql("delete from hospitals.hospital").update();
    jdbc.sql("delete from identity.app_user").update();
    hospital = UUID.randomUUID();
    String hash = new BCryptPasswordEncoder(10).encode(PW);
    tx.executeWithoutResult(
        s -> {
          jdbc.sql("insert into hospitals.hospital (id, name) values (?, 'H')")
              .param(hospital)
              .update();
          jdbc.sql(
                  "insert into identity.app_user (id, email, password_hash, name, role, hospital_id) values (?, 'h@test.dev', ?, 'H', 'HOSPITAL', ?)")
              .params(hospital, hash, hospital)
              .update();
          jdbc.sql(
                  "insert into identity.app_user (id, email, password_hash, name, role) values (?, 'sa@test.dev', ?, 'S', 'SUPER_ADMIN')")
              .params(UUID.randomUUID(), hash)
              .update();
          jdbc.sql(
                  "insert into identity.app_user (id, email, password_hash, name, role) values (?, 'lonely@test.dev', ?, 'L', 'HOSPITAL_MANAGER')")
              .params(UUID.randomUUID(), hash)
              .update();
        });
  }

  String login(String email) throws Exception {
    return JsonPath.read(
        mvc.perform(
                post("/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + email + "\",\"password\":\"" + PW + "\"}"))
            .andReturn()
            .getResponse()
            .getContentAsString(),
        "$.access_token");
  }

  static byte[] png() throws Exception {
    BufferedImage image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
    for (int x = 0; x < 32; x++)
      for (int y = 0; y < 32; y++) image.setRGB(x, y, (x * 8) << 16 | (y * 8) << 8);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, "png", out);
    return out.toByteArray();
  }

  ResultActions upload(String token, String folder, String name, String type, byte[] content)
      throws Exception {
    MockMultipartHttpServletRequestBuilder b = multipart("/v1/file/upload");
    if (content != null) b.file(new MockMultipartFile("file", name, type, content));
    if (folder != null) b.param("folder", folder);
    return mvc.perform(b.header("Authorization", "Bearer " + token));
  }

  @Test
  void imageBecomesWebpWithTheSanitisedKey() throws Exception {
    upload(login("h@test.dev"), "claims", "Scan One.png", "image/png", png())
        .andExpect(status().isCreated())
        .andExpect(
            jsonPath("$.key")
                .value(
                    org.hamcrest.Matchers.matchesPattern("claims/Scan_One_[0-9a-f-]{36}\\.webp")))
        .andExpect(jsonPath("$.url").doesNotExist());
    var stored = STORAGE.files.values().iterator().next();
    assertThat(stored.contentType()).isEqualTo("image/webp");
    assertThat(new String(stored.content(), 0, 4, StandardCharsets.US_ASCII)).isEqualTo("RIFF");
    assertThat(new String(stored.content(), 8, 4, StandardCharsets.US_ASCII)).isEqualTo("WEBP");
  }

  @Test
  void pdfAndExcelKeepTheirExtensionAndProfilesGetAPublicUrl() throws Exception {
    String h = login("h@test.dev");
    upload(h, "claims", "discharge summary.pdf", "application/pdf", "%PDF-1.4 test".getBytes())
        .andExpect(status().isCreated())
        .andExpect(
            jsonPath("$.key")
                .value(
                    org.hamcrest.Matchers.matchesPattern(
                        "claims/discharge_summary_[0-9a-f-]{36}\\.pdf")));
    upload(
            h,
            "claims",
            "report.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            new byte[27])
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.key").value(org.hamcrest.Matchers.endsWith(".xlsx")));
    upload(login("sa@test.dev"), "profiles", "avatar.png", "image/png", png())
        .andExpect(status().isCreated())
        .andExpect(
            jsonPath("$.url")
                .value(org.hamcrest.Matchers.startsWith("http://files.test/profiles/avatar_")));
  }

  @Test
  void longNamesAreCutAndOddCharactersReplaced() throws Exception {
    upload(
            login("sa@test.dev"),
            "hospitals",
            "ä b/c" + "x".repeat(80) + ".pdf",
            "application/pdf",
            new byte[10])
        .andExpect(status().isCreated());
    String key = STORAGE.files.keySet().iterator().next();
    assertThat(key).matches("hospitals/[A-Za-z0-9_-]{1,50}_[0-9a-f-]{36}\\.pdf");
  }

  @Test
  void ownerScopeIsTheHospitalOrAdmin() throws Exception {
    upload(login("h@test.dev"), "claims", "a.pdf", "application/pdf", new byte[10])
        .andExpect(status().isCreated());
    upload(login("sa@test.dev"), "claims", "b.pdf", "application/pdf", new byte[10])
        .andExpect(status().isCreated());
    assertThat(STORAGE.files.values().stream().map(f -> f.metadata().get("owner-scope")).toList())
        .containsExactlyInAnyOrder(hospital.toString(), "admin");
    upload(login("lonely@test.dev"), "claims", "c.pdf", "application/pdf", new byte[10])
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message").value("No hospital assigned to this user"));
  }

  @Test
  void badRequestsUsePocMessages() throws Exception {
    String h = login("h@test.dev");
    upload(h, "other", "a.png", "image/png", png())
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message")
                .value("Invalid folder. Only \"profiles\", \"claims\" or \"hospitals\" allowed."));
    upload(h, "claims", null, null, null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("File ['file'] is required!"));
    upload(h, "claims", "a.txt", "text/plain", "hello".getBytes())
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message")
                .value(
                    org.hamcrest.Matchers.startsWith(
                        "Invalid file type. Only the following types are allowed: image/jpeg,image/png,")));
    upload(h, "claims", "bad.png", "image/png", "not an image".getBytes())
        .andExpect(status().isBadRequest());
    mvc.perform(
            multipart("/v1/file/upload")
                .file(new MockMultipartFile("file", "a.png", "image/png", png()))
                .param("folder", "claims"))
        .andExpect(status().isUnauthorized());
    assertThat(STORAGE.files).isEmpty();
  }

  @Test
  void exactlyTenMegabytesIsAcceptedAndOneByteMoreIsRefused() throws Exception {
    String h = login("h@test.dev");
    upload(h, "claims", "ok.pdf", "application/pdf", new byte[10 * 1024 * 1024])
        .andExpect(status().isCreated());
    upload(h, "claims", "big.pdf", "application/pdf", new byte[10 * 1024 * 1024 + 1])
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("File too large, Max: 10 MB"));
  }

  @Test
  void bulkUploadChecksEveryFileBeforeStoringAny() throws Exception {
    String h = login("h@test.dev");
    MockMultipartHttpServletRequestBuilder good =
        multipart("/v1/file/bulkUpload").param("folder", "claims");
    good.file(new MockMultipartFile("files", "b1.png", "image/png", png()));
    good.file(new MockMultipartFile("files", "b2.pdf", "application/pdf", new byte[10]));
    mvc.perform(good.header("Authorization", "Bearer " + h))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.length()").value(2))
        .andExpect(jsonPath("$[0].key").value(org.hamcrest.Matchers.endsWith(".webp")));
    assertThat(STORAGE.files).hasSize(2);

    STORAGE.files.clear();
    MockMultipartHttpServletRequestBuilder mixed =
        multipart("/v1/file/bulkUpload").param("folder", "claims");
    mixed.file(new MockMultipartFile("files", "ok.pdf", "application/pdf", new byte[10]));
    mixed.file(new MockMultipartFile("files", "bad.txt", "text/plain", new byte[10]));
    mvc.perform(mixed.header("Authorization", "Bearer " + h)).andExpect(status().isBadRequest());
    assertThat(STORAGE.files).as("all or nothing").isEmpty();

    MockMultipartHttpServletRequestBuilder many =
        multipart("/v1/file/bulkUpload").param("folder", "claims");
    for (int i = 0; i < 7; i++)
      many.file(new MockMultipartFile("files", "m" + i + ".png", "image/png", png()));
    mvc.perform(many.header("Authorization", "Bearer " + h))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Too many files"));
    mvc.perform(
            multipart("/v1/file/bulkUpload")
                .param("folder", "claims")
                .header("Authorization", "Bearer " + h))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Upload atleast 1 or max 6 files!"));
  }
}
