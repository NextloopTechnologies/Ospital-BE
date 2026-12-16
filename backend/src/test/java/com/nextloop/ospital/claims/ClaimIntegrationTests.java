package com.nextloop.ospital.claims;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nextloop.ospital.FakeStorageConfig;
import com.nextloop.ospital.TestcontainersConfig;
import com.nextloop.ospital.claims.ClaimEvents.Assigned;
import com.nextloop.ospital.claims.ClaimEvents.Created;
import com.nextloop.ospital.claims.ClaimEvents.Updated;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

/** Claim routes 16 to 21 of docs/migration/inventory.md. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, FakeStorageConfig.class})
@RecordApplicationEvents
class ClaimIntegrationTests {
  static final String PW = "secret1";
  static final String DOC = "{\"fileName\":\"claims/a_1.pdf\",\"type\":\"ICP\"}";

  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired TransactionTemplate tx;
  @Autowired ApplicationEvents events;
  UUID hospitalA;
  UUID hospitalB;
  UUID patientA;
  UUID patientB;
  UUID adminId;

  @BeforeEach
  void seed() {
    jdbc.sql("delete from claims.document").update();
    jdbc.sql("delete from claims.query").update();
    jdbc.sql("delete from claims.enhancement").update();
    jdbc.sql("delete from claims.claim").update();
    jdbc.sql("delete from hospitals.patient").update();
    jdbc.sql("delete from hospitals.hospital").update();
    jdbc.sql("delete from identity.app_user").update();
    jdbc.sql("alter sequence claims.claim_ref_seq restart with 1").update();
    String hash = new BCryptPasswordEncoder(10).encode(PW);
    tx.executeWithoutResult(
        s -> {
          hospitalA = hospital("a@test.dev", "Hospital A", hash);
          hospitalB = hospital("b@test.dev", "Hospital B", hash);
          user("sa@test.dev", "SUPER_ADMIN", null, hash);
          adminId = user("admin@test.dev", "ADMIN", null, hash);
          user("ma@test.dev", "HOSPITAL_MANAGER", hospitalA, hash);
          user("lonely@test.dev", "HOSPITAL_MANAGER", null, hash);
        });
    patientA = patient("Asha Patel", hospitalA);
    patientB = patient("Meera Shah", hospitalB);
  }

  UUID hospital(String email, String name, String hash) {
    UUID id = UUID.randomUUID();
    jdbc.sql("insert into hospitals.hospital (id, name, hospital_name) values (?, ?, ?)")
        .params(id, name, name)
        .update();
    jdbc.sql(
            "insert into identity.app_user (id, email, password_hash, name, role, hospital_id) values (?, ?, ?, ?, 'HOSPITAL', ?)")
        .params(id, email, hash, name, id)
        .update();
    return id;
  }

  UUID user(String email, String role, UUID hospitalId, String hash) {
    UUID id = UUID.randomUUID();
    jdbc.sql(
            "insert into identity.app_user (id, email, password_hash, name, role, hospital_id) values (?, ?, ?, ?, ?, ?)")
        .params(id, email, hash, email, role, hospitalId)
        .update();
    return id;
  }

  UUID patient(String name, UUID hospital) {
    UUID id = UUID.randomUUID();
    jdbc.sql("insert into hospitals.patient (id, name, age, hospital_id) values (?, ?, 40, ?)")
        .params(id, name, hospital)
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

  String body(UUID patient, String extra) {
    return "{\"patientId\":\""
        + patient
        + "\",\"doctorName\":\"Dr. Mehta\",\"tpaName\":\"Medi Assist\","
        + "\"insuranceCompany\":\"Star Health\","
        + extra
        + "\"documents\":["
        + DOC
        + "]}";
  }

  String create(String token, UUID patient, String extra) throws Exception {
    return JsonPath.read(
        asJson(token, post("/v1/claims"), body(patient, extra))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString(),
        "$.refNumber");
  }

  // ------------------------------------------------------------ create

  @Test
  void createReturnsTheSummaryNumbersClaimsInOrderAndAnnouncesIt() throws Exception {
    String a = login("a@test.dev");
    asJson(a, post("/v1/claims"), body(patientA, "\"isPreAuth\":true,\"description\":\"Knee\","))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.refNumber").value("CLM-00001"))
        .andExpect(jsonPath("$.doctorName").value("Dr. Mehta"))
        .andExpect(jsonPath("$.documents[0].fileName").value("claims/a_1.pdf"))
        .andExpect(jsonPath("$.documents[0].insuranceRequestId").exists());
    assertThat(create(a, patientA, "")).isEqualTo("CLM-00002");
    var created = events.stream(Created.class).toList();
    assertThat(created).hasSize(2);
    assertThat(created.get(0).preAuthDone()).isTrue();
    assertThat(created.get(0).documentCount()).isEqualTo(1);
    assertThat(created.get(0).hospitalId()).isEqualTo(hospitalA);
  }

  @Test
  void createChecksPatientScopeSuperAdminAndDocuments() throws Exception {
    String a = login("a@test.dev");
    asJson(a, post("/v1/claims"), body(patientB, ""))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Invalid patient ID"));
    asJson(a, post("/v1/claims"), body(UUID.randomUUID(), "")).andExpect(status().isBadRequest());
    asJson(a, post("/v1/claims"), body(patientA, "").replace("[" + DOC + "]", "[]"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Failed to create documents!"));
    assertThat(jdbc.sql("select count(*) from claims.claim").query(Long.class).single())
        .as("a failed create leaves nothing behind (Q2)")
        .isZero();
    // an admin may use any patient
    asJson(login("admin@test.dev"), post("/v1/claims"), body(patientB, ""))
        .andExpect(status().isCreated());
    jdbc.sql("delete from identity.app_user where role = 'SUPER_ADMIN'").update();
    asJson(a, post("/v1/claims"), body(patientA, ""))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("No SuperAdmin found!"));
  }

  @Test
  void createValidationUsesPocWording() throws Exception {
    String a = login("a@test.dev");
    asJson(a, post("/v1/claims"), "{\"patientId\":\"" + patientA + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("doctorName must be a string"))
        .andExpect(jsonPath("$.message[3]").value("documents must be an array"));
    asJson(a, post("/v1/claims"), body(patientA, "").replace("\"ICP\"", "\"NOPE\""))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]")
                .value(
                    org.hamcrest.Matchers.startsWith(
                        "documents.0.type must be one of the following values: ICP,")));
    asJson(a, post("/v1/claims"), body(patientA, "\"status\":\"NOPE\","))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]")
                .value(
                    org.hamcrest.Matchers.startsWith(
                        "status must be one of the following values: PENDING,")));
  }

  @Test
  void datesAcceptADateAloneAsMidnightInIndiaAndMoneyIsCheckedAndKeptWithTwoDecimals()
      throws Exception {
    String a = login("a@test.dev");
    asJson(
            a,
            post("/v1/claims"),
            body(patientA, "\"dateOfAdmission\":\"2026-11-20\",\"totalBill\":\"85000.5\","))
        .andExpect(status().isCreated());
    as(a, get("/v1/claims/CLM-00001"))
        .andExpect(jsonPath("$.dateOfAdmission").value("2026-11-19T18:30:00.000Z"))
        .andExpect(jsonPath("$.totalBill").value("85000.50"));
    asJson(a, post("/v1/claims"), body(patientA, "\"dateOfAdmission\":\"yesterday\","))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]").value("dateOfAdmission must be a valid ISO 8601 date string"));
    asJson(a, post("/v1/claims"), body(patientA, "\"totalBill\":\"85,000\","))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]")
                .value(org.hamcrest.Matchers.startsWith("totalBill must be a number")));
  }

  @Test
  void settledOnCreateSetsTheSettlementDates() throws Exception {
    String ref = create(login("admin@test.dev"), patientA, "\"status\":\"SETTLED\",");
    as(login("admin@test.dev"), get("/v1/claims/" + ref))
        .andExpect(jsonPath("$.settlementDate").isNotEmpty())
        .andExpect(jsonPath("$.updatedSettlementDate").isNotEmpty());
  }

  // ------------------------------------------------------------ list and detail

  @Test
  void listAndDetailAreScopedAndAManagerWithoutAHospitalIsRefused() throws Exception {
    String a = login("a@test.dev");
    String b = login("b@test.dev");
    create(a, patientA, "");
    create(b, patientB, "");
    as(a, get("/v1/claims")).andExpect(jsonPath("$.total").value(1));
    as(login("ma@test.dev"), get("/v1/claims")).andExpect(jsonPath("$.total").value(1));
    as(login("admin@test.dev"), get("/v1/claims")).andExpect(jsonPath("$.total").value(2));
    as(a, get("/v1/claims/CLM-00002")).andExpect(status().isNotFound());
    as(login("lonely@test.dev"), get("/v1/claims"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message").value("No hospital assigned to this user"));
    as(login("lonely@test.dev"), get("/v1/claims/CLM-00001")).andExpect(status().isForbidden());
  }

  @Test
  void listFiltersByTextNamesStatusAndSorts() throws Exception {
    String admin = login("admin@test.dev");
    create(login("a@test.dev"), patientA, "\"status\":\"DRAFT\",");
    create(login("b@test.dev"), patientB, "\"status\":\"SETTLED\",");
    as(admin, get("/v1/claims").param("patientName", "asha").param("hospitalName", "hospital b"))
        .andExpect(jsonPath("$.total").value(2)); // patient OR hospital
    as(admin, get("/v1/claims").param("patientName", "nobody"))
        .andExpect(jsonPath("$.total").value(0));
    as(admin, get("/v1/claims").param("status", "DRAFT,SETTLED"))
        .andExpect(jsonPath("$.total").value(2));
    as(admin, get("/v1/claims").param("status", "DRAFT").param("status", "APPROVED"))
        .andExpect(jsonPath("$.total").value(1));
    as(admin, get("/v1/claims").param("status", "NOPE"))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]")
                .value(org.hamcrest.Matchers.startsWith("each value in status must be one of")));
    as(admin, get("/v1/claims").param("doctorName", "MEHTA").param("tpaName", "medi"))
        .andExpect(jsonPath("$.total").value(2));
    as(admin, get("/v1/claims").param("refNumber", "%")).andExpect(jsonPath("$.total").value(0));
    as(admin, get("/v1/claims").param("assigneeName", "admin"))
        .andExpect(jsonPath("$.total").value(0));
    as(
            admin,
            get("/v1/claims")
                .param("sortBy", "refNumber")
                .param("sortOrder", "asc")
                .param("take", "1"))
        .andExpect(jsonPath("$.data[0].refNumber").value("CLM-00001"));
    as(admin, get("/v1/claims").param("sortBy", "nope")).andExpect(status().isBadRequest());
    as(admin, get("/v1/claims").param("createdFrom", "2000-01-01").param("createdTo", "2999-01-01"))
        .andExpect(jsonPath("$.total").value(2));
    as(admin, get("/v1/claims").param("createdFrom", "bad")).andExpect(status().isBadRequest());
  }

  @Test
  void detailListsPatientHospitalAssigneeAndOnlyTheClaimsOwnDocuments() throws Exception {
    String admin = login("admin@test.dev");
    String ref = create(login("a@test.dev"), patientA, "");
    asJson(admin, patch("/v1/claims/assign/" + ref), "{\"assignedTo\":\"" + adminId + "\"}")
        .andExpect(status().isOk());
    as(admin, get("/v1/claims/" + ref))
        .andExpect(jsonPath("$.patient.name").value("Asha Patel"))
        .andExpect(jsonPath("$.patient.hospital.name").value("Hospital A"))
        .andExpect(jsonPath("$.assignee.id").value(adminId.toString()))
        .andExpect(jsonPath("$.documents.length()").value(1))
        .andExpect(jsonPath("$.documents[0].url").value("http://files.test/claims/a_1.pdf"))
        .andExpect(jsonPath("$.queries.length()").value(0))
        .andExpect(jsonPath("$.enhancements.length()").value(0));
  }

  // ------------------------------------------------------------ assign

  @Test
  void assignIsForAdminsAndNamesTheAssignee() throws Exception {
    String ref = create(login("a@test.dev"), patientA, "");
    String a = login("a@test.dev");
    asJson(a, patch("/v1/claims/assign/" + ref), "{\"assignedTo\":\"" + adminId + "\"}")
        .andExpect(status().isForbidden());
    String admin = login("admin@test.dev");
    asJson(admin, patch("/v1/claims/assign/" + ref), "{}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("assignedTo must be a string"));
    asJson(
            admin,
            patch("/v1/claims/assign/" + ref),
            "{\"assignedTo\":\"" + UUID.randomUUID() + "\"}")
        .andExpect(status().isNotFound());
    asJson(admin, patch("/v1/claims/assign/CLM-99999"), "{\"assignedTo\":\"" + adminId + "\"}")
        .andExpect(status().isNotFound());
    asJson(admin, patch("/v1/claims/assign/" + ref), "{\"assignedTo\":\"" + adminId + "\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.assignedTo").value(adminId.toString()));
    assertThat(events.stream(Assigned.class).toList()).hasSize(1);
    assertThat(events.stream(Assigned.class).findFirst().get().assigneeId()).isEqualTo(adminId);
  }

  // ------------------------------------------------------------ update

  @Test
  void updateNeedsAnAssigneeUnlessBasicAndReportsWhatChanged() throws Exception {
    String a = login("a@test.dev");
    String admin = login("admin@test.dev");
    String ref = create(a, patientA, "\"status\":\"DRAFT\",");
    asJson(a, patch("/v1/claims/" + ref), "{\"description\":\"x\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Assign User first!"));
    asJson(
            a,
            patch("/v1/claims/" + ref),
            "{\"isBasicClaimUpdate\":true,\"description\":\"Edited\",\"status\":\"PENDING\"}")
        .andExpect(status().isOk());
    as(a, get("/v1/claims/" + ref))
        .andExpect(jsonPath("$.description").value("Edited"))
        .andExpect(jsonPath("$.status").value("PENDING"));

    asJson(admin, patch("/v1/claims/assign/" + ref), "{\"assignedTo\":\"" + adminId + "\"}");
    asJson(a, patch("/v1/claims/" + ref), "{\"status\":\"SENT_TO_TPA\",\"isPreAuth\":true}")
        .andExpect(status().isOk());
    Updated u = events.stream(Updated.class).reduce((x, y) -> y).orElseThrow();
    assertThat(u.oldStatus()).isEqualTo("PENDING");
    assertThat(u.newStatus()).isEqualTo("SENT_TO_TPA");
    assertThat(u.newPreAuth()).isTrue();
    assertThat(u.notifyUserId()).isEqualTo(adminId);
  }

  @Test
  void settledOnUpdateKeepsAGivenSettlementDateAndAlwaysBumpsTheUpdatedOne() throws Exception {
    String a = login("a@test.dev");
    String admin = login("admin@test.dev");
    String ref = create(a, patientA, "");
    asJson(admin, patch("/v1/claims/assign/" + ref), "{\"assignedTo\":\"" + adminId + "\"}");
    asJson(
            admin,
            patch("/v1/claims/" + ref),
            "{\"status\":\"SETTLED\",\"settlementDate\":\"2026-12-01T00:00:00.000Z\",\"settlementAmount\":\"120000\"}")
        .andExpect(status().isOk());
    as(admin, get("/v1/claims/" + ref))
        .andExpect(jsonPath("$.settlementDate").value("2026-12-01T00:00:00.000Z"))
        .andExpect(jsonPath("$.updatedSettlementDate").isNotEmpty())
        .andExpect(jsonPath("$.settlementAmount").value("120000.00"));
    asJson(admin, patch("/v1/claims/" + ref), "{\"settlementDate\":\"2026-12-02\"}")
        .andExpect(status().isOk());
  }

  @Test
  void updateScopesPatientsAndDocuments() throws Exception {
    String a = login("a@test.dev");
    String b = login("b@test.dev");
    String ref = create(a, patientA, "");
    String other = create(b, patientB, "");
    asJson(
        login("admin@test.dev"),
        patch("/v1/claims/assign/" + ref),
        "{\"assignedTo\":\"" + adminId + "\"}");
    asJson(b, patch("/v1/claims/" + ref), "{\"description\":\"x\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Invalid claim ID"));
    asJson(a, patch("/v1/claims/" + ref), "{\"patientId\":\"" + patientB + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Invalid patient ID"));

    String added =
        asJson(
                a,
                patch("/v1/claims/" + ref),
                "{\"documents\":[{\"fileName\":\"claims/b_2.pdf\",\"type\":\"DIAGNOSTIC\"}]}")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.documents.length()").value(1))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String docId = JsonPath.read(added, "$.documents[0].id");
    asJson(
            a,
            patch("/v1/claims/" + ref),
            "{\"documents\":[{\"id\":\""
                + docId
                + "\",\"fileName\":\"claims/c_3.pdf\",\"type\":\"OTHER\",\"remark\":\"edited\"}]}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.documents[0].type").value("OTHER"));
    asJson(
        login("admin@test.dev"),
        patch("/v1/claims/assign/" + other),
        "{\"assignedTo\":\"" + adminId + "\"}");
    asJson(
            b,
            patch("/v1/claims/" + other),
            "{\"documents\":[{\"id\":\"" + docId + "\",\"fileName\":\"x\",\"type\":\"OTHER\"}]}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Invalid document ID: " + docId));
    as(a, get("/v1/claims/" + ref)).andExpect(jsonPath("$.documents.length()").value(2));
  }

  // ------------------------------------------------------------ delete

  @Test
  void onlyDraftClaimsInScopeAreDeletedWithTheirDocumentsAndFiles() throws Exception {
    String a = login("a@test.dev");
    String draft = create(a, patientA, "\"status\":\"DRAFT\",");
    String pending = create(a, patientA, "");
    FakeStorageConfig.STORAGE.put(
        "claims/a_1.pdf", new byte[1], "application/pdf", java.util.Map.of());
    as(a, delete("/v1/claims/" + pending))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Claim not found or not a draft claim!"));
    as(login("b@test.dev"), delete("/v1/claims/" + draft)).andExpect(status().isBadRequest());
    as(a, delete("/v1/claims/" + draft))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.refNumber").value(draft));
    assertThat(jdbc.sql("select count(*) from claims.claim").query(Long.class).single())
        .isEqualTo(1);
    assertThat(FakeStorageConfig.STORAGE.files).doesNotContainKey("claims/a_1.pdf");
  }

  @Test
  void aDraftWithEnhancementsOrQueriesIsAConflictNotAServerError() throws Exception {
    String a = login("a@test.dev");
    String draft = create(a, patientA, "\"status\":\"DRAFT\",");
    jdbc.sql(
            "insert into claims.enhancement (id, claim_id, number_of_days) select gen_random_uuid(), id, 2 from claims.claim")
        .update();
    as(a, delete("/v1/claims/" + draft)).andExpect(status().isConflict());
    assertThat(jdbc.sql("select count(*) from claims.claim").query(Long.class).single())
        .isEqualTo(1);
  }

  // ------------------------------------------------------------ patients ask claims

  @Test
  void thePatientListSeesClaimCountsFromClaims() throws Exception {
    String a = login("a@test.dev");
    create(a, patientA, "\"status\":\"DRAFT\",");
    as(a, get("/v1/patients"))
        .andExpect(jsonPath("$.data[0].claimCount").value(1))
        .andExpect(jsonPath("$.data[0].singleClaimRefNumber").value("CLM-00001"))
        .andExpect(jsonPath("$.data[0].isClaimStatusDraft").value(true));
    as(a, delete("/v1/patients/" + patientA))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Cannot delete patient with existing claims"));
  }
}
