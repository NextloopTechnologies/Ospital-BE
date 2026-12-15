package com.nextloop.ospital.claims;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nextloop.ospital.FakeStorageConfig;
import com.nextloop.ospital.TestcontainersConfig;
import com.nextloop.ospital.claims.ClaimEvents.EnhancementRaised;
import com.nextloop.ospital.claims.ClaimEvents.EnhancementUpdated;
import com.nextloop.ospital.claims.ClaimEvents.QueryRaised;
import com.nextloop.ospital.claims.ClaimEvents.QueryUpdated;
import java.util.UUID;
import org.hamcrest.Matchers;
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

/** Routes 22 to 25 of docs/migration/inventory.md. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, FakeStorageConfig.class})
@RecordApplicationEvents
class EnhancementAndQueryIntegrationTests {
  static final String PW = "secret1";
  static final String DOC = "{\"fileName\":\"claims/a_1.pdf\",\"type\":\"OTHER\"}";

  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired TransactionTemplate tx;
  @Autowired ApplicationEvents events;
  UUID patientA;
  UUID patientB;
  UUID adminId;
  String claimA; // id of a claim of hospital A (unassigned)
  String refA;

  @BeforeEach
  void seed() throws Exception {
    jdbc.sql("delete from claims.document").update();
    jdbc.sql("delete from claims.query").update();
    jdbc.sql("delete from claims.enhancement").update();
    jdbc.sql("delete from claims.claim").update();
    jdbc.sql("delete from hospitals.patient").update();
    jdbc.sql("delete from hospitals.hospital").update();
    jdbc.sql("delete from identity.app_user").update();
    String hash = new BCryptPasswordEncoder(10).encode(PW);
    UUID[] h = new UUID[2];
    tx.executeWithoutResult(
        s -> {
          h[0] = hospital("a@test.dev", hash);
          h[1] = hospital("b@test.dev", hash);
          jdbc.sql(
                  "insert into identity.app_user (id, email, password_hash, name, role) values (?, 'sa@test.dev', ?, 'S', 'SUPER_ADMIN')")
              .params(UUID.randomUUID(), hash)
              .update();
          adminId = UUID.randomUUID();
          jdbc.sql(
                  "insert into identity.app_user (id, email, password_hash, name, role) values (?, 'admin@test.dev', ?, 'Admin', 'ADMIN')")
              .params(adminId, hash)
              .update();
        });
    patientA = patient(h[0]);
    patientB = patient(h[1]);
    String created =
        asJson(
                login("a@test.dev"),
                post("/v1/claims"),
                "{\"patientId\":\""
                    + patientA
                    + "\",\"doctorName\":\"D\",\"tpaName\":\"T\",\"insuranceCompany\":\"I\",\"documents\":["
                    + DOC
                    + "]}")
            .andReturn()
            .getResponse()
            .getContentAsString();
    refA = JsonPath.read(created, "$.refNumber");
    claimA = JsonPath.read(created, "$.id");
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

  String enhancementBody(String claimId, String extra) {
    return "{\"insuranceRequestId\":\""
        + claimId
        + "\",\"numberOfDays\":3,"
        + extra
        + "\"documents\":["
        + DOC
        + "]}";
  }

  String newEnhancement(String token) throws Exception {
    return JsonPath.read(
        asJson(token, post("/v1/enhancements"), enhancementBody(claimA, "\"notes\":\"Extra\","))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString(),
        "$.id");
  }

  // ------------------------------------------------------------ enhancements

  @Test
  void createWorksOnAnUnassignedClaimAndAnnouncesItWithoutAnAssignee() throws Exception {
    asJson(
            login("a@test.dev"),
            post("/v1/enhancements"),
            enhancementBody(claimA, "\"notes\":\"Extra\",\"doctorName\":\"Dr\","))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.refNumber").value(refA))
        .andExpect(jsonPath("$.numberofDays").value(3))
        .andExpect(jsonPath("$.status").value("PENDING"))
        .andExpect(jsonPath("$.notes").value("Extra"))
        .andExpect(jsonPath("$.documents[0].enhancementId").isNotEmpty())
        .andExpect(jsonPath("$.documents[0].insuranceRequestId").value(claimA));
    var raised = events.stream(EnhancementRaised.class).findFirst().orElseThrow();
    assertThat(raised.assigneeId()).as("D15: nobody to notify, still created").isNull();
    assertThat(raised.documentCount()).isEqualTo(1);
  }

  @Test
  void createRulesAndMessages() throws Exception {
    String a = login("a@test.dev");
    asJson(a, post("/v1/enhancements"), enhancementBody(claimA, "\"status\":\"APPROVED\","))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("No status are allowed on create!"));
    asJson(login("b@test.dev"), post("/v1/enhancements"), enhancementBody(claimA, ""))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Invalid claim ID"));
    asJson(a, post("/v1/enhancements"), enhancementBody(claimA, "").replace("[" + DOC + "]", "[]"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Failed to create documents!"));
    assertThat(jdbc.sql("select count(*) from claims.enhancement").query(Long.class).single())
        .as("nothing left behind")
        .isZero();
    asJson(
            a,
            post("/v1/enhancements"),
            enhancementBody(claimA, "").replace("\"numberOfDays\":3", "\"numberOfDays\":\"x\""))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("numberOfDays must be an integer number"));
    asJson(a, post("/v1/enhancements"), enhancementBody(claimA, "\"status\":\"SETTLED\","))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]").value("SENT_TO_TPA,QUERIED,APPROVED,DENIED are allowed!"));
  }

  @Test
  void updateChangesStatusAndDocumentsInsideTheCallersHospital() throws Exception {
    String a = login("a@test.dev");
    String id = newEnhancement(a);
    asJson(a, patch("/v1/enhancements/" + id), "{\"status\":\"APPROVED\",\"notes\":\"Revised\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("APPROVED"))
        .andExpect(jsonPath("$.documents").doesNotExist());
    var updated = events.stream(EnhancementUpdated.class).findFirst().orElseThrow();
    assertThat(updated.oldStatus()).isEqualTo("PENDING");
    assertThat(updated.newStatus()).isEqualTo("APPROVED");

    String withDoc =
        asJson(
                a,
                patch("/v1/enhancements/" + id),
                "{\"documents\":[{\"fileName\":\"claims/b_2.pdf\",\"type\":\"ENHANCEMENT_ESTIMATE\"}]}")
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String docId = JsonPath.read(withDoc, "$.documents[0].id");
    asJson(
            a,
            patch("/v1/enhancements/" + id),
            "{\"documents\":[{\"id\":\""
                + docId
                + "\",\"fileName\":\"claims/c_3.pdf\",\"type\":\"OTHER\"}]}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.documents[0].fileName").value("claims/c_3.pdf"));
    asJson(
            a,
            patch("/v1/enhancements/" + id),
            "{\"documents\":[{\"id\":\""
                + UUID.randomUUID()
                + "\",\"fileName\":\"x\",\"type\":\"OTHER\"}]}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value(Matchers.startsWith("Invalid document ID: ")));
    asJson(login("b@test.dev"), patch("/v1/enhancements/" + id), "{\"notes\":\"x\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Invalid enhancement ID"));
    asJson(a, patch("/v1/enhancements/not-an-id"), "{\"notes\":\"x\"}")
        .andExpect(status().isBadRequest());
    asJson(a, patch("/v1/enhancements/" + id), "{\"status\":\"SETTLED\"}")
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]").value("SENT_TO_TPA,QUERIED,APPROVED,DENIED are allowed!"));
  }

  // ------------------------------------------------------------ queries

  @Test
  void queryCreateLinksDocumentsAndChecksTheEnhancementBelongsToTheClaim() throws Exception {
    String admin = login("admin@test.dev");
    String enhancement = newEnhancement(login("a@test.dev"));
    asJson(
            admin,
            post("/v1/queries"),
            "{\"insuranceRequestId\":\""
                + claimA
                + "\",\"notes\":\"Need card\",\"documents\":["
                + DOC
                + "]}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.refNumber").value(refA))
        .andExpect(jsonPath("$.enhancementId").doesNotExist())
        .andExpect(jsonPath("$.documents[0].enhancementId").value((Object) null));
    asJson(
            admin,
            post("/v1/queries"),
            "{\"insuranceRequestId\":\""
                + claimA
                + "\",\"enhancementId\":\""
                + enhancement
                + "\",\"notes\":\"Why 3 days\",\"documents\":["
                + DOC
                + "]}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.enhancementId").value(enhancement))
        .andExpect(jsonPath("$.documents[0].enhancementId").value(enhancement));
    assertThat(events.stream(QueryRaised.class).map(QueryRaised::forEnhancement).toList())
        .containsExactly(false, true);

    asJson(
            admin,
            post("/v1/queries"),
            "{\"insuranceRequestId\":\""
                + claimA
                + "\",\"isResolved\":true,\"documents\":["
                + DOC
                + "]}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Resolved details can't be added on create!"));
    asJson(
            admin,
            post("/v1/queries"),
            "{\"insuranceRequestId\":\""
                + claimA
                + "\",\"enhancementId\":\""
                + UUID.randomUUID()
                + "\",\"documents\":["
                + DOC
                + "]}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Invalid enhancement ID"));
    asJson(
            login("b@test.dev"),
            post("/v1/queries"),
            "{\"insuranceRequestId\":\"" + claimA + "\",\"documents\":[" + DOC + "]}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Invalid claim ID"));
  }

  @Test
  void queryUpdateResolvesItAndTheClaimDetailNestsQueriesUnderTheirEnhancement() throws Exception {
    String admin = login("admin@test.dev");
    String a = login("a@test.dev");
    String enhancement = newEnhancement(a);
    String top =
        JsonPath.read(
            asJson(
                    admin,
                    post("/v1/queries"),
                    "{\"insuranceRequestId\":\""
                        + claimA
                        + "\",\"notes\":\"Need card\",\"documents\":["
                        + DOC
                        + "]}")
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$.id");
    asJson(
        admin,
        post("/v1/queries"),
        "{\"insuranceRequestId\":\""
            + claimA
            + "\",\"enhancementId\":\""
            + enhancement
            + "\",\"notes\":\"Why\",\"documents\":["
            + DOC
            + "]}");

    asJson(
            a,
            patch("/v1/queries/" + top),
            "{\"isResolved\":true,\"resolvedRemarks\":\"Attached\",\"documents\":[{\"fileName\":\"claims/d_4.pdf\",\"type\":\"DISCHARGE_SUMMARY\"}]}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.notes").value("Need card"));
    assertThat(events.stream(QueryUpdated.class).findFirst().orElseThrow().resolved()).isTrue();
    asJson(login("b@test.dev"), patch("/v1/queries/" + top), "{\"notes\":\"x\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Invalid query ID"));

    as(a, get("/v1/claims/" + refA))
        .andExpect(jsonPath("$.queries.length()").value(1))
        .andExpect(jsonPath("$.queries[0].isResolved").value(true))
        .andExpect(jsonPath("$.queries[0].documents.length()").value(2))
        .andExpect(jsonPath("$.enhancements.length()").value(1))
        .andExpect(jsonPath("$.enhancements[0].queries.length()").value(1))
        .andExpect(jsonPath("$.enhancements[0].queries[0].notes").value("Why"))
        .andExpect(jsonPath("$.enhancements[0].documents.length()").value(1));
  }
}
