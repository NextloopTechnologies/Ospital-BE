package com.nextloop.ospital.claims;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nextloop.ospital.FakeStorageConfig;
import com.nextloop.ospital.TestcontainersConfig;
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

/** Dashboard (route 34 of docs/migration/inventory.md) with a small known data set. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, FakeStorageConfig.class})
class DashboardIntegrationTests {
  static final String PW = "secret1";
  static final String RANGE_FROM = "2000-01-01";
  static final String RANGE_TO = "2999-12-31";

  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired TransactionTemplate tx;
  UUID hospitalA;
  UUID hospitalB;

  @BeforeEach
  void seed() {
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
                  "insert into identity.app_user (id, email, password_hash, name, role, hospital_id) values (?, 'ma@test.dev', ?, 'M', 'HOSPITAL_MANAGER', ?)")
              .params(UUID.randomUUID(), hash, hospitalA)
              .update();
          jdbc.sql(
                  "insert into identity.app_user (id, email, password_hash, name, role) values (?, 'lonely@test.dev', ?, 'L', 'HOSPITAL_MANAGER')")
              .params(UUID.randomUUID(), hash)
              .update();
        });
    UUID p1 = patient(hospitalA);
    UUID p2 = patient(hospitalA);
    UUID p3 = patient(hospitalB);
    // hospital A: 4 claims: settled (80%), settled (quoted 0, ignored), pending, draft; B: 1
    // pending
    claim(p1, hospitalA, "SETTLED", "Medi Assist", "Star Health", "80", "100");
    claim(p1, hospitalA, "SETTLED", "Medi Assist", "Star Health", "50", "0");
    claim(p2, hospitalA, "PENDING", "Paramount", "Star Health", null, null);
    claim(p2, hospitalA, "DRAFT", "Medi Assist", "HDFC", null, null);
    claim(p3, hospitalB, "PENDING", "Medi Assist", "Star Health", null, null);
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

  UUID patient(UUID hospital) {
    UUID id = UUID.randomUUID();
    jdbc.sql("insert into hospitals.patient (id, name, age, hospital_id) values (?, 'P', 40, ?)")
        .params(id, hospital)
        .update();
    return id;
  }

  int seq = 0;

  void claim(
      UUID patient,
      UUID hospital,
      String status,
      String tpa,
      String insurer,
      String settled,
      String quoted) {
    jdbc.sql(
            "insert into claims.claim (id, ref_number, patient_id, hospital_id, doctor_name, insurance_company, tpa_name, status, settlement_amount, actual_quoted_amount) values (?, ?, ?, ?, 'D', ?, ?, ?, cast(? as numeric), cast(? as numeric))")
        .params(
            UUID.randomUUID(),
            "CLM-9" + (++seq),
            patient,
            hospital,
            insurer,
            tpa,
            status,
            settled,
            quoted)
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

  ResultActions dashboard(String email, String... params) throws Exception {
    MockHttpServletRequestBuilder b =
        get("/v1/dashboard").header("Authorization", "Bearer " + login(email));
    for (int i = 0; i < params.length; i += 2) b.param(params[i], params[i + 1]);
    return mvc.perform(b);
  }

  @Test
  void adminSeesTotalsPercentagesAndHospitalGrowth() throws Exception {
    dashboard("sa@test.dev", "fromDate", RANGE_FROM, "toDate", RANGE_TO)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.monthlyClaims").value(5))
        .andExpect(jsonPath("$.totalSettlements").value(2))
        .andExpect(jsonPath("$.totalPatients").value(3))
        .andExpect(jsonPath("$.percentageSettled").value("40.00"))
        .andExpect(jsonPath("$.percentagePending").value("40.00"))
        .andExpect(jsonPath("$.percentageEnhancement").value("0.00"))
        .andExpect(jsonPath("$.oneYear").value(0));
    dashboard("sa@test.dev", "fromDate", RANGE_FROM, "toDate", "2000-06-01")
        .andExpect(jsonPath("$.monthlyClaims").value(0))
        .andExpect(jsonPath("$.percentageSettled").value("0.00"));
    dashboard(
            "sa@test.dev",
            "fromDate",
            RANGE_FROM,
            "toDate",
            RANGE_TO,
            "hospitalUserId",
            hospitalA.toString())
        .andExpect(jsonPath("$.monthlyClaims").value(4))
        .andExpect(jsonPath("$.totalPatients").value(2));
    dashboard(
            "sa@test.dev",
            "fromDate",
            RANGE_FROM,
            "toDate",
            RANGE_TO,
            "hospitalUserId",
            "not-an-id")
        .andExpect(jsonPath("$.monthlyClaims").value(0));
  }

  @Test
  void hospitalUsersSeeTheirOwnNumbersWithBreakdowns() throws Exception {
    for (String email : new String[] {"a@test.dev", "ma@test.dev"}) {
      dashboard(email, "fromDate", RANGE_FROM, "toDate", RANGE_TO)
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.totalClaims").value(4))
          .andExpect(jsonPath("$.activeClaims").value(1))
          .andExpect(jsonPath("$.totalPatients").value(2))
          .andExpect(jsonPath("$.averageSettlementPercentage").value("80.00"))
          .andExpect(jsonPath("$.percentageSettled").value("50.00"))
          .andExpect(jsonPath("$.claimsByTPA[0].name").value("Medi Assist"))
          .andExpect(jsonPath("$.claimsByTPA[0].count").value(3))
          .andExpect(jsonPath("$.claimsByInsuranceCompany[0].name").value("Star Health"))
          .andExpect(jsonPath("$.claimsByInsuranceCompany[0].count").value(3));
    }
    dashboard("b@test.dev", "fromDate", RANGE_FROM, "toDate", RANGE_TO)
        .andExpect(jsonPath("$.totalClaims").value(1))
        .andExpect(jsonPath("$.averageSettlementPercentage").value("0.00"));
  }

  @Test
  void datesAreRequiredAndAManagerNeedsAHospital() throws Exception {
    dashboard("sa@test.dev")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("fromDate must be a Date instance"))
        .andExpect(jsonPath("$.message[1]").value("toDate must be a Date instance"));
    dashboard("sa@test.dev", "fromDate", "x", "toDate", "y").andExpect(status().isBadRequest());
    dashboard("lonely@test.dev", "fromDate", RANGE_FROM, "toDate", RANGE_TO)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Invalid HospitalID!"));
  }
}
