package com.nextloop.ospital.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nextloop.ospital.FakeStorageConfig;
import com.nextloop.ospital.TestcontainersConfig;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

/** Routes 37 and 38 of docs/migration/inventory.md and PoC recordings 206 to 216. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, FakeStorageConfig.class})
class FileDownloadAndDeleteIntegrationTests {
  static final String PW = "secret1";
  static final String KEY = "claims/Scan_One_1ac74f03-1656-4a3a-8251-61936ac7925f.webp";

  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired TransactionTemplate tx;
  UUID hospitalA;
  UUID hospitalB;
  UUID patientA;

  @BeforeEach
  void seed() throws Exception {
    FakeStorageConfig.STORAGE.files.clear();
    jdbc.sql("delete from claims.document").update();
    jdbc.sql("delete from claims.query").update();
    jdbc.sql("delete from claims.enhancement").update();
    jdbc.sql("delete from claims.claim").update();
    jdbc.sql("delete from hospitals.patient").update();
    jdbc.sql("delete from hospitals.hospital").update();
    jdbc.sql("delete from identity.app_user").update();
    String hash = new BCryptPasswordEncoder(10).encode(PW);
    tx.executeWithoutResult(
        s -> {
          hospitalA = hospital("a@test.dev", hash);
          hospitalB = hospital("b@test.dev", hash);
          jdbc.sql(
                  "insert into identity.app_user (id, email, password_hash, name, role) values (?, 'sa@test.dev', ?, 'S', 'SUPER_ADMIN')")
              .params(UUID.randomUUID(), hash)
              .update();
          jdbc.sql(
                  "insert into identity.app_user (id, email, password_hash, name, role) values (?, 'lonely@test.dev', ?, 'L', 'HOSPITAL_MANAGER')")
              .params(UUID.randomUUID(), hash)
              .update();
        });
    patientA = UUID.randomUUID();
    jdbc.sql("insert into hospitals.patient (id, name, age, hospital_id) values (?, 'Asha', 40, ?)")
        .params(patientA, hospitalA)
        .update();
    // a claim of hospital A with one document
    asJson(
            login("a@test.dev"),
            post("/v1/claims"),
            "{\"patientId\":\""
                + patientA
                + "\",\"doctorName\":\"D\",\"tpaName\":\"T\",\"insuranceCompany\":\"I\",\"documents\":[{\"fileName\":\""
                + KEY
                + "\",\"type\":\"ICP\"}]}")
        .andExpect(status().isCreated());
    FakeStorageConfig.STORAGE.put(
        KEY, new byte[1], "image/webp", Map.of("owner-scope", hospitalA.toString()));
  }

  UUID hospital(String email, String hash) {
    UUID id = UUID.randomUUID();
    jdbc.sql("insert into hospitals.hospital (id, name, hospital_name) values (?, ?, ?)")
        .params(id, email, email)
        .update();
    jdbc.sql(
            "insert into identity.app_user (id, email, password_hash, name, role, hospital_id) values (?, ?, ?, ?, 'HOSPITAL', ?)")
        .params(id, email, hash, email, id)
        .update();
    return id;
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

  ResultActions as(String token, MockHttpServletRequestBuilder b) throws Exception {
    return mvc.perform(b.header("Authorization", "Bearer " + token));
  }

  ResultActions asJson(String token, MockHttpServletRequestBuilder b, String body)
      throws Exception {
    return as(token, b.contentType(MediaType.APPLICATION_JSON).content(body));
  }

  // ---------------------------------------------------------------- download

  @Test
  void ownerAndAdminGetALinkAndTheOriginalName() throws Exception {
    as(login("a@test.dev"), get("/v1/file/download-url").param("key", KEY))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fileName").value("Scan_One.webp"))
        .andExpect(jsonPath("$.url").value("http://files.test/" + KEY + "?name=Scan_One.webp"));
    as(login("sa@test.dev"), get("/v1/file/download-url").param("key", KEY))
        .andExpect(status().isOk());
  }

  @Test
  void otherHospitalsAndUnknownKeysAre404WithoutRevealingAnything() throws Exception {
    as(login("b@test.dev"), get("/v1/file/download-url").param("key", KEY))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Document not found"))
        .andExpect(jsonPath("$.error").value("Not Found"));
    as(login("sa@test.dev"), get("/v1/file/download-url").param("key", "claims/none.png"))
        .andExpect(status().isNotFound());
    as(login("lonely@test.dev"), get("/v1/file/download-url").param("key", KEY))
        .andExpect(status().isForbidden());
  }

  @Test
  void theKeyParameterIsValidatedWithPocMessages() throws Exception {
    String sa = login("sa@test.dev");
    as(sa, get("/v1/file/download-url"))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]").value("key must be shorter than or equal to 512 characters"))
        .andExpect(jsonPath("$.message[1]").value("key should not be empty"))
        .andExpect(jsonPath("$.message[2]").value("key must be a string"));
    as(sa, get("/v1/file/download-url").param("key", ""))
        .andExpect(jsonPath("$.message[0]").value("key should not be empty"));
    as(sa, get("/v1/file/download-url").param("key", "x".repeat(513)))
        .andExpect(status().isBadRequest());
  }

  // ---------------------------------------------------------------- delete

  @Test
  void aHospitalDeletesItsOwnFilesAndTheirDocumentRecords() throws Exception {
    as(
            login("a@test.dev"),
            delete("/v1/file/bulkDelete")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fileNames\":[\"" + KEY + "\"]}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deletedFiles[0]").value(KEY));
    assertThat(FakeStorageConfig.STORAGE.files).doesNotContainKey(KEY);
    assertThat(jdbc.sql("select count(*) from claims.document").query(Long.class).single())
        .isZero();
  }

  @Test
  void aHospitalMayDeleteAnUnattachedFileItUploadedButNotSomeoneElses() throws Exception {
    FakeStorageConfig.STORAGE.put(
        "claims/mine_1.pdf",
        new byte[1],
        "application/pdf",
        Map.of("owner-scope", hospitalA.toString()));
    FakeStorageConfig.STORAGE.put(
        "claims/theirs_1.pdf",
        new byte[1],
        "application/pdf",
        Map.of("owner-scope", hospitalB.toString()));
    String a = login("a@test.dev");
    as(
            a,
            delete("/v1/file/bulkDelete")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fileNames\":[\"claims/theirs_1.pdf\"]}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message").value("Not allowed to delete file: claims/theirs_1.pdf"));
    as(
            a,
            delete("/v1/file/bulkDelete")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fileNames\":[\"claims/mine_1.pdf\"]}"))
        .andExpect(status().isOk());
    as(
            login("b@test.dev"),
            delete("/v1/file/bulkDelete")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fileNames\":[\"" + KEY + "\"]}"))
        .andExpect(status().isForbidden());
    assertThat(FakeStorageConfig.STORAGE.files).containsKey("claims/theirs_1.pdf").containsKey(KEY);
    as(
            login("sa@test.dev"),
            delete("/v1/file/bulkDelete")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fileNames\":[\"claims/theirs_1.pdf\"]}"))
        .andExpect(status().isOk());
  }

  @Test
  void theBodyIsValidatedWithPocMessages() throws Exception {
    String sa = login("sa@test.dev");
    as(
            sa,
            delete("/v1/file/bulkDelete")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fileNames\":[]}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("At least one file must be provided."));
    as(
            sa,
            delete("/v1/file/bulkDelete")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fileNames\":[\"a\",\"a\"]}"))
        .andExpect(jsonPath("$.message[0]").value("Duplicate file names are not allowed."));
    String eleven = "[\"a\",\"b\",\"c\",\"d\",\"e\",\"f\",\"g\",\"h\",\"i\",\"j\",\"k\"]";
    as(
            sa,
            delete("/v1/file/bulkDelete")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fileNames\":" + eleven + "}"))
        .andExpect(jsonPath("$.message[0]").value("You can delete a maximum of 10 files at once."));
  }
}
