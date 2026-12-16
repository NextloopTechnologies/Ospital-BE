package com.nextloop.ospital.hospitals;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nextloop.ospital.TestcontainersConfig;
import com.nextloop.ospital.hospitals.PatientClaimSummaries.ClaimSummary;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Patient routes 10 to 15 of docs/migration/inventory.md. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({
  TestcontainersConfig.class,
  PatientIntegrationTests.Claims.class,
  com.nextloop.ospital.FakeStorageConfig.class
})
class PatientIntegrationTests {
  static final String PW = "secret1";

  /** Stands in for the claims module: patient id to its claims. */
  static final Map<UUID, ClaimSummary> CLAIMS = new ConcurrentHashMap<>();

  @TestConfiguration
  static class Claims {
    @Bean
    @Primary
    PatientClaimSummaries claims() {
      return ids -> {
        Map<UUID, ClaimSummary> result = new ConcurrentHashMap<>();
        ids.forEach(
            id -> {
              if (CLAIMS.containsKey(id)) result.put(id, CLAIMS.get(id));
            });
        return result;
      };
    }
  }

  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired org.springframework.transaction.support.TransactionTemplate tx;
  UUID hospitalA;
  UUID hospitalB;

  @BeforeEach
  void seed() {
    CLAIMS.clear();
    jdbc.sql("delete from hospitals.patient").update();
    jdbc.sql("delete from hospitals.hospital").update();
    jdbc.sql("delete from identity.app_user").update();
    // one transaction: a hospital and its login point at each other (checked at commit)
    tx.executeWithoutResult(
        status -> {
          hospitalA = hospital("a@test.dev", "Hospital A");
          hospitalB = hospital("b@test.dev", "Hospital B");
          user("sa@test.dev", "SUPER_ADMIN", null);
          user("ma@test.dev", "HOSPITAL_MANAGER", hospitalA);
          user("lonely@test.dev", "HOSPITAL_MANAGER", null);
        });
  }

  UUID hospital(String email, String name) {
    UUID id = UUID.randomUUID();
    jdbc.sql("insert into hospitals.hospital (id, name) values (?, ?)").params(id, name).update();
    jdbc.sql(
            "insert into identity.app_user (id, email, password_hash, name, role, hospital_id) values (?, ?, ?, ?, 'HOSPITAL', ?)")
        .params(id, email, new BCryptPasswordEncoder(10).encode(PW), name, id)
        .update();
    return id;
  }

  void user(String email, String role, UUID hospitalId) {
    jdbc.sql(
            "insert into identity.app_user (id, email, password_hash, name, role, hospital_id) values (?, ?, ?, ?, ?, ?)")
        .params(
            UUID.randomUUID(),
            email,
            new BCryptPasswordEncoder(10).encode(PW),
            email,
            role,
            hospitalId)
        .update();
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

  String createAs(String token, String body) throws Exception {
    return JsonPath.read(
        asJson(token, post("/v1/patients"), body)
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString(),
        "$.id");
  }

  @Test
  void createUsesTheCallersHospitalAndAdminsMustNameOne() throws Exception {
    String a = login("a@test.dev");
    asJson(a, post("/v1/patients"), "{\"name\":\"Asha Patel\",\"age\":40}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.hospitalUserId").value(hospitalA.toString()))
        .andExpect(jsonPath("$.url").value((Object) null));
    asJson(login("ma@test.dev"), post("/v1/patients"), "{\"name\":\"Kiran Rao\",\"age\":61}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.hospitalUserId").value(hospitalA.toString()));
    String sa = login("sa@test.dev");
    asJson(sa, post("/v1/patients"), "{\"name\":\"Meera Shah\",\"age\":33}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("HospitalId is required for ADMIN/SUPER_ADMIN"));
    asJson(
            sa,
            post("/v1/patients"),
            "{\"name\":\"Meera Shah\",\"age\":33,\"hospitalId\":\"" + hospitalB + "\"}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.hospitalUserId").value(hospitalB.toString()));
    asJson(
            sa,
            post("/v1/patients"),
            "{\"name\":\"Meera Shah\",\"age\":33,\"hospitalId\":\"" + UUID.randomUUID() + "\"}")
        .andExpect(status().isNotFound());
  }

  @Test
  void managerWithoutAHospitalFailsClosed() throws Exception {
    String lonely = login("lonely@test.dev");
    for (MockHttpServletRequestBuilder b :
        new MockHttpServletRequestBuilder[] {
          get("/v1/patients"),
          get("/v1/patients/dropdown"),
          get("/v1/patients/" + UUID.randomUUID())
        }) {
      as(lonely, b)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.message").value("HOSPITAL_MANAGER should have hospitalId"));
    }
    asJson(lonely, post("/v1/patients"), "{\"name\":\"Abc\",\"age\":3}")
        .andExpect(status().isBadRequest());
  }

  @Test
  void validationUsesPocWording() throws Exception {
    String a = login("a@test.dev");
    asJson(a, post("/v1/patients"), "{\"name\":\"ab\",\"age\":30}")
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]").value("name must be longer than or equal to 3 characters"));
    asJson(a, post("/v1/patients"), "{\"name\":\"Asha\",\"age\":\"old\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("age must be an integer number"));
    asJson(a, post("/v1/patients"), "{\"name\":\"Asha\",\"age\":30.5}")
        .andExpect(status().isBadRequest());
    as(a, get("/v1/patients").param("age", "x"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("age must be an integer number"));
    as(a, get("/v1/patients").param("sortBy", "nope")).andExpect(status().isBadRequest());
  }

  @Test
  void listIsScopedFiltersAndShowsClaimFacts() throws Exception {
    String a = login("a@test.dev");
    String sa = login("sa@test.dev");
    String asha = createAs(a, "{\"name\":\"Asha Patel\",\"age\":40}");
    createAs(a, "{\"name\":\"Ravi Kumar\",\"age\":55}");
    createAs(sa, "{\"name\":\"Meera Shah\",\"age\":33,\"hospitalId\":\"" + hospitalB + "\"}");
    CLAIMS.put(UUID.fromString(asha), new ClaimSummary(1, "CLM-00001", true));

    as(a, get("/v1/patients")).andExpect(jsonPath("$.total").value(2));
    as(a, get("/v1/patients").param("hospitalId", hospitalB.toString()))
        .andExpect(jsonPath("$.total").value(2));
    as(sa, get("/v1/patients")).andExpect(jsonPath("$.total").value(3));
    as(sa, get("/v1/patients").param("hospitalId", hospitalB.toString()))
        .andExpect(jsonPath("$.total").value(1));
    as(a, get("/v1/patients").param("name", "ASHA").param("age", "40"))
        .andExpect(jsonPath("$.total").value(1))
        .andExpect(jsonPath("$.data[0].claimCount").value(1))
        .andExpect(jsonPath("$.data[0].singleClaimRefNumber").value("CLM-00001"))
        .andExpect(jsonPath("$.data[0].isClaimStatusDraft").value(true));
    as(a, get("/v1/patients").param("name", "ravi"))
        .andExpect(jsonPath("$.data[0].claimCount").value(0))
        .andExpect(jsonPath("$.data[0].singleClaimRefNumber").value((Object) null))
        .andExpect(jsonPath("$.data[0].isClaimStatusDraft").value(false));
    CLAIMS.put(UUID.fromString(asha), new ClaimSummary(2, "CLM-00001", true));
    as(a, get("/v1/patients").param("name", "asha"))
        .andExpect(jsonPath("$.data[0].claimCount").value(2))
        .andExpect(jsonPath("$.data[0].singleClaimRefNumber").value((Object) null))
        .andExpect(jsonPath("$.data[0].isClaimStatusDraft").value(false));
    as(a, get("/v1/patients").param("name", "%")).andExpect(jsonPath("$.total").value(0));
  }

  @Test
  void dropdownIsNewestFirstWithHospitalName() throws Exception {
    String a = login("a@test.dev");
    createAs(a, "{\"name\":\"Asha Patel\",\"age\":40}");
    createAs(a, "{\"name\":\"Ravi Kumar\",\"age\":55}");
    as(a, get("/v1/patients/dropdown"))
        .andExpect(jsonPath("$.length()").value(2))
        .andExpect(jsonPath("$[0].name").value("Ravi Kumar"))
        .andExpect(jsonPath("$[0].hospital.name").value("Hospital A"));
    as(a, get("/v1/patients/dropdown").param("search", "asha"))
        .andExpect(jsonPath("$.length()").value(1));
    as(login("sa@test.dev"), get("/v1/patients/dropdown"))
        .andExpect(jsonPath("$.length()").value(2));
  }

  @Test
  void getUpdateAndDeleteStayInsideTheCallersHospital() throws Exception {
    String a = login("a@test.dev");
    String b = login("b@test.dev");
    String sa = login("sa@test.dev");
    String id = createAs(a, "{\"name\":\"Asha Patel\",\"age\":40}");

    as(a, get("/v1/patients/" + id)).andExpect(status().isOk());
    as(b, get("/v1/patients/" + id)).andExpect(status().isNotFound());
    asJson(b, patch("/v1/patients/" + id), "{\"age\":1}").andExpect(status().isNotFound());
    as(b, delete("/v1/patients/" + id)).andExpect(status().isNotFound());
    as(sa, get("/v1/patients/" + id)).andExpect(status().isOk());

    asJson(a, patch("/v1/patients/" + id), "{\"age\":41,\"hospitalId\":\"" + hospitalB + "\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.age").value(41))
        .andExpect(jsonPath("$.hospitalUserId").value(hospitalA.toString()));
    asJson(sa, patch("/v1/patients/" + id), "{\"name\":\"Asha P\"}")
        .andExpect(jsonPath("$.name").value("Asha P"));

    CLAIMS.put(UUID.fromString(id), new ClaimSummary(1, "CLM-00001", false));
    as(a, delete("/v1/patients/" + id))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Cannot delete patient with existing claims"));
    CLAIMS.clear();
    as(a, delete("/v1/patients/" + id))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id));
    as(a, get("/v1/patients/" + id)).andExpect(status().isNotFound());
    assertThat(jdbc.sql("select count(*) from hospitals.patient").query(Long.class).single())
        .isZero();
  }

  @Test
  void deletingAPatientAlsoRemovesItsStoredFile() throws Exception {
    String a = login("a@test.dev");
    String id =
        createAs(a, "{\"name\":\"Asha Patel\",\"age\":40,\"fileName\":\"claims/report_1.pdf\"}");
    com.nextloop.ospital.FakeStorageConfig.STORAGE.put(
        "claims/report_1.pdf", new byte[1], "application/pdf", Map.of());
    as(a, delete("/v1/patients/" + id)).andExpect(status().isOk());
    assertThat(com.nextloop.ospital.FakeStorageConfig.STORAGE.files)
        .doesNotContainKey("claims/report_1.pdf");
  }

  @Test
  void deletingAnUnknownPatientIs404() throws Exception {
    as(login("a@test.dev"), delete("/v1/patients/" + UUID.randomUUID()))
        .andExpect(status().isNotFound());
  }
}
