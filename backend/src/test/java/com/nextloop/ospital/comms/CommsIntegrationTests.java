package com.nextloop.ospital.comms;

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
import java.util.List;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

/** Comments and notifications (routes 26 to 33) and the news that claims send to them. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, FakeStorageConfig.class})
@TestPropertySource(properties = "hms.leads.api-key=test-key")
class CommsIntegrationTests {
  static final String PW = "secret1";
  static final String DOC = "{\"fileName\":\"claims/a_1.pdf\",\"type\":\"OTHER\"}";

  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired TransactionTemplate tx;
  UUID hospitalA;
  UUID hospitalB;
  UUID patientA;
  UUID adminId;
  UUID superId;
  String claimId;
  String ref;

  @BeforeEach
  void seed() throws Exception {
    for (String t :
        new String[] {
          "audit.activity_log",
          "comms.comment",
          "comms.notification",
          "claims.document",
          "claims.query",
          "claims.enhancement",
          "claims.claim",
          "hospitals.patient",
          "hospitals.hospital",
          "identity.app_user"
        }) {
      jdbc.sql("delete from " + t).update();
    }
    jdbc.sql("alter sequence claims.claim_ref_seq restart with 1").update();
    String hash = new BCryptPasswordEncoder(10).encode(PW);
    tx.executeWithoutResult(
        s -> {
          hospitalA = hospital("a@test.dev", "Hospital A", hash);
          hospitalB = hospital("b@test.dev", "Hospital B", hash);
          superId = user("sa@test.dev", "Super", "SUPER_ADMIN", null, hash);
          adminId = user("admin@test.dev", "Admin", "ADMIN", null, hash);
          user("ma@test.dev", "Manager A", "HOSPITAL_MANAGER", hospitalA, hash);
          user("lonely@test.dev", "Lonely", "HOSPITAL_MANAGER", null, hash);
        });
    patientA = UUID.randomUUID();
    jdbc.sql("insert into hospitals.patient (id, name, age, hospital_id) values (?, 'Asha', 40, ?)")
        .params(patientA, hospitalA)
        .update();
    String created =
        asJson(
                login("a@test.dev"),
                post("/v1/claims"),
                "{\"patientId\":\""
                    + patientA
                    + "\",\"doctorName\":\"D\",\"tpaName\":\"T\",\"insuranceCompany\":\"I\",\"isPreAuth\":true,\"documents\":["
                    + DOC
                    + "]}")
            .andReturn()
            .getResponse()
            .getContentAsString();
    claimId = JsonPath.read(created, "$.id");
    ref = JsonPath.read(created, "$.refNumber");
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

  UUID user(String email, String name, String role, UUID hospitalId, String hash) {
    UUID id = UUID.randomUUID();
    jdbc.sql(
            "insert into identity.app_user (id, email, password_hash, name, role, hospital_id) values (?, ?, ?, ?, ?, ?)")
        .params(id, email, hash, name, role, hospitalId)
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

  long count(String sql, Object... params) {
    return jdbc.sql(sql).params(params).query(Long.class).single();
  }

  // ------------------------------------------------------------ news from claims

  @Test
  void creatingAClaimWritesChatLinesNotificationsAndActivityLikeThePoc() {
    // hospital A created claim: chat line + notification for A, notification for the super admin,
    // pre-auth line for the super admin, documents line for A and a notification for the super
    // admin
    assertThat(
            count(
                "select count(*) from comms.comment where claim_id = ?::uuid and type = 'SYSTEM' and is_read",
                claimId))
        .isEqualTo(3);
    assertThat(
            jdbc.sql("select message from comms.notification where user_id = ? order by created_at")
                .param(hospitalA)
                .query(String.class)
                .list())
        .containsExactly(
            "Hospital A created claim " + ref, "Hospital A uploaded 1 document(s) for " + ref);
    assertThat(
            jdbc.sql("select message from comms.notification where user_id = ? order by created_at")
                .param(superId)
                .query(String.class)
                .list())
        .containsExactly(
            "Hospital A created claim " + ref,
            "Hospital A marked pre-auth as done for " + ref,
            "Hospital A uploaded 1 document(s) for " + ref);
    assertThat(
            count(
                "select count(*) from audit.activity_log where target_type = 'InsuranceRequest' and target_id = ?",
                claimId))
        .isEqualTo(5);
  }

  @Test
  void aFailedRequestLeavesNoNews() throws Exception {
    long before = count("select count(*) from comms.notification");
    asJson(
            login("a@test.dev"),
            post("/v1/claims"),
            "{\"patientId\":\""
                + patientA
                + "\",\"doctorName\":\"D\",\"tpaName\":\"T\",\"insuranceCompany\":\"I\",\"documents\":[]}")
        .andExpect(status().isBadRequest());
    assertThat(count("select count(*) from comms.notification")).isEqualTo(before);
  }

  @Test
  void deletingAClaimKeepsItsChatLines() throws Exception {
    String a = login("a@test.dev");
    String draft =
        JsonPath.read(
            asJson(
                    a,
                    post("/v1/claims"),
                    "{\"patientId\":\""
                        + patientA
                        + "\",\"doctorName\":\"D\",\"tpaName\":\"T\",\"insuranceCompany\":\"I\",\"status\":\"DRAFT\",\"documents\":["
                        + DOC
                        + "]}")
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$.refNumber");
    as(a, delete("/v1/claims/" + draft)).andExpect(status().isOk());
    assertThat(
            count("select count(*) from comms.comment where claim_id is null and type = 'SYSTEM'"))
        .isGreaterThanOrEqualTo(2);
  }

  @Test
  void aWebsiteEnquiryNotifiesEveryAdminAndSuperAdmin() throws Exception {
    mvc.perform(
            post("/v1/leads")
                .header("x-leads-key", "test-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Ann\",\"hospital\":\"Metro\",\"phone\":\"9876543210\"}"))
        .andExpect(status().isCreated());
    List<String> messages =
        jdbc.sql(
                "select message from comms.notification where user_id in (?, ?) and message like 'New website%'")
            .params(superId, adminId)
            .query(String.class)
            .list();
    assertThat(messages)
        .containsExactly(
            "New website enquiry: Ann (Metro) — 9876543210",
            "New website enquiry: Ann (Metro) — 9876543210");
  }

  // ------------------------------------------------------------ comments

  @Test
  void createComment() throws Exception {
    String a = login("a@test.dev");
    String sa = login("sa@test.dev");
    asJson(
            a,
            post("/v1/comments"),
            "{\"text\":\"Please review\",\"type\":\"NOTE\",\"insuranceRequestId\":\""
                + claimId
                + "\"}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.hospitalId").value(hospitalA.toString()))
        .andExpect(jsonPath("$.isRead").value(false))
        .andExpect(jsonPath("$.fileUrl").value((Object) null));
    asJson(
            sa,
            post("/v1/comments"),
            "{\"text\":\"x\",\"type\":\"NOTE\",\"insuranceRequestId\":\"" + claimId + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Hospital Id is required"));
    asJson(
            sa,
            post("/v1/comments"),
            "{\"text\":\"TPA\",\"type\":\"QUERY\",\"insuranceRequestId\":\""
                + claimId
                + "\",\"hospitalId\":\""
                + hospitalA
                + "\"}")
        .andExpect(status().isCreated());
    asJson(
            a,
            post("/v1/comments"),
            "{\"text\":\"x\",\"type\":\"HOSPITAL_NOTE\",\"hospitalId\":\"" + hospitalA + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Role HOSPITAL can't post manager comments"));
    asJson(
            sa,
            post("/v1/comments"),
            "{\"text\":\"x\",\"type\":\"HOSPITAL_NOTE\",\"hospitalId\":\""
                + hospitalA
                + "\",\"insuranceRequestId\":\""
                + claimId
                + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message")
                .value("HOSPITAL_NOTE with insuranceRequestId both can't be used at same time."));
    asJson(
            a,
            post("/v1/comments"),
            "{\"text\":\"x\",\"type\":\"NOTE\",\"insuranceRequestId\":\""
                + UUID.randomUUID()
                + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Invalid claim ID"));
    asJson(
            sa,
            post("/v1/comments"),
            "{\"text\":\"x\",\"type\":\"SYSTEM\",\"insuranceRequestId\":\""
                + claimId
                + "\",\"hospitalId\":\""
                + hospitalA
                + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("SYSTEM comments cannot be created manually"));
    asJson(
            login("ma@test.dev"),
            post("/v1/comments"),
            "{\"text\":\"x\",\"type\":\"HOSPITAL_NOTE\"}")
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]").value("hospitalId must be provided if type is HOSPITAL_NOTE"));
    asJson(
            login("ma@test.dev"),
            post("/v1/comments"),
            "{\"text\":\"Manager reply\",\"type\":\"HOSPITAL_NOTE\",\"hospitalId\":\""
                + hospitalB
                + "\"}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.hospitalId").value(hospitalA.toString()));
    asJson(
            login("lonely@test.dev"),
            post("/v1/comments"),
            "{\"text\":\"x\",\"type\":\"HOSPITAL_NOTE\",\"hospitalId\":\"" + hospitalA + "\"}")
        .andExpect(status().isBadRequest());
  }

  @Test
  void listRulesScopeAndPaging() throws Exception {
    String a = login("a@test.dev");
    String sa = login("sa@test.dev");
    for (int i = 1; i <= 3; i++) {
      asJson(
          sa,
          post("/v1/comments"),
          "{\"text\":\"c"
              + i
              + "\",\"type\":\"TPA_REPLY\",\"insuranceRequestId\":\""
              + claimId
              + "\",\"hospitalId\":\""
              + hospitalA
              + "\"}");
    }
    as(a, get("/v1/comments"))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message")
                .value(
                    "insuranceRequestId/claim uuid is required in query param for Role HOSPITAL"));
    as(
            a,
            get("/v1/comments")
                .param("insuranceRequestId", claimId)
                .param("hospitalId", hospitalA.toString()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Role HOSPITAL can only access claim comments"));
    as(
            a,
            get("/v1/comments")
                .param("insuranceRequestId", claimId)
                .param("type", "TPA_REPLY")
                .param("take", "2"))
        .andExpect(jsonPath("$.length()").value(2))
        .andExpect(jsonPath("$[0].text").value("c3"))
        .andExpect(jsonPath("$[0].creator.name").value("Super"));
    String firstPage =
        as(
                sa,
                get("/v1/comments")
                    .param("insuranceRequestId", claimId)
                    .param("type", "TPA_REPLY")
                    .param("take", "2"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String cursor = JsonPath.read(firstPage, "$[1].id");
    as(
            sa,
            get("/v1/comments")
                .param("insuranceRequestId", claimId)
                .param("type", "TPA_REPLY")
                .param("take", "2")
                .param("cursor", cursor))
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].text").value("c1"));
    as(
            sa,
            get("/v1/comments")
                .param("insuranceRequestId", claimId)
                .param("type", "TPA_REPLY")
                .param("take", "-2")
                .param("cursor", cursor))
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].text").value("c3"));
    as(sa, get("/v1/comments").param("take", "0")).andExpect(jsonPath("$.length()").value(0));
    as(sa, get("/v1/comments").param("take", "51")).andExpect(status().isBadRequest());
    as(sa, get("/v1/comments").param("type", "NOPE"))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]")
                .value(
                    "type must be one of the following values: NOTE, QUERY, TPA_REPLY, SYSTEM, HOSPITAL_NOTE"));
  }

  @Test
  void managerChatsUnreadCountsListAndMarkRead() throws Exception {
    String sa = login("sa@test.dev");
    String ma = login("ma@test.dev");
    asJson(
        sa,
        post("/v1/comments"),
        "{\"text\":\"from admin\",\"type\":\"HOSPITAL_NOTE\",\"hospitalId\":\""
            + hospitalA
            + "\"}");
    asJson(
        ma,
        post("/v1/comments"),
        "{\"text\":\"from manager\",\"type\":\"HOSPITAL_NOTE\",\"hospitalId\":\""
            + hospitalA
            + "\"}");
    as(ma, get("/v1/comments/manager_chats_unReadCount")).andExpect(jsonPath("$.count").value(1));
    as(sa, get("/v1/comments/manager_chats_unReadCount")).andExpect(jsonPath("$.count").value(1));
    as(login("a@test.dev"), get("/v1/comments/manager_chats_unReadCount"))
        .andExpect(status().isForbidden());
    as(sa, get("/v1/comments/list_manager_comments"))
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].text").value("from manager"))
        .andExpect(jsonPath("$[0].hospitalName").value("Hospital A"))
        .andExpect(jsonPath("$[0].creatorName").value("Manager A"))
        .andExpect(jsonPath("$[0].unreadCount").value(2));
    // the manager reading the chat marks the admin's line read
    as(ma, get("/v1/comments").param("hospitalId", hospitalA.toString()))
        .andExpect(status().isOk());
    as(ma, get("/v1/comments/manager_chats_unReadCount")).andExpect(jsonPath("$.count").value(0));
    as(sa, patch("/v1/comments/markRead/" + hospitalA)).andExpect(jsonPath("$.count").value(1));
    as(sa, patch("/v1/comments/markRead/" + UUID.randomUUID()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Invalid HospitalID!"));
    as(login("a@test.dev"), patch("/v1/comments/markRead/" + hospitalA))
        .andExpect(status().isForbidden());
    as(login("lonely@test.dev"), get("/v1/comments/manager_chats_unReadCount"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void markClaimReadMarksTheOtherSidesComments() throws Exception {
    String a = login("a@test.dev");
    String sa = login("sa@test.dev");
    asJson(
        a,
        post("/v1/comments"),
        "{\"text\":\"hospital says\",\"type\":\"NOTE\",\"insuranceRequestId\":\""
            + claimId
            + "\"}");
    asJson(
        sa,
        post("/v1/comments"),
        "{\"text\":\"admin says\",\"type\":\"NOTE\",\"insuranceRequestId\":\""
            + claimId
            + "\",\"hospitalId\":\""
            + hospitalA
            + "\"}");
    asJson(sa, patch("/v1/comments/mark_read"), "{\"insuranceRequestId\":\"" + claimId + "\"}")
        .andExpect(jsonPath("$.updatedCount").value(1));
    asJson(a, patch("/v1/comments/mark_read"), "{\"insuranceRequestId\":\"" + claimId + "\"}")
        .andExpect(jsonPath("$.updatedCount").value(1));
    asJson(a, patch("/v1/comments/mark_read"), "{\"insuranceRequestId\":\"" + claimId + "\"}")
        .andExpect(jsonPath("$.updatedCount").value(0));
    asJson(a, patch("/v1/comments/mark_read"), "{}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("insuranceRequestId is required"));
    mvc.perform(
            patch("/v1/comments/mark_read").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized());
  }

  // ------------------------------------------------------------ notifications

  @Test
  void notificationsListFilterAndMarkRead() throws Exception {
    String a = login("a@test.dev");
    as(a, get("/v1/notifications"))
        .andExpect(jsonPath("$.total").value(2))
        .andExpect(jsonPath("$.data.length()").value(2))
        .andExpect(
            jsonPath("$.data[0].message").value("Hospital A uploaded 1 document(s) for " + ref));
    as(a, get("/v1/notifications").param("isRead", "maybe"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("isRead must be a boolean string"));
    String first =
        JsonPath.read(
            as(a, get("/v1/notifications").param("sortOrder", "asc"))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$.data[0].id");
    asJson(
            a,
            patch("/v1/notifications"),
            "{\"markAllRead\":false,\"batchRead\":[\"" + first + "\"]}")
        .andExpect(jsonPath("$.count").value(1));
    as(a, get("/v1/notifications").param("isRead", "false"))
        .andExpect(jsonPath("$.total").value(1))
        .andExpect(jsonPath("$.data.length()").value(1));
    asJson(a, patch("/v1/notifications"), "{\"markAllRead\":false,\"batchRead\":[]}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("batchRead should not be empty"));
    asJson(a, patch("/v1/notifications"), "{\"markAllRead\":false,\"batchRead\":[\"abc\"]}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("each value in batchRead must be a UUID"));
    asJson(a, patch("/v1/notifications"), "{}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("markAllRead must be a boolean value"));
    asJson(a, patch("/v1/notifications"), "{\"markAllRead\":true}")
        .andExpect(jsonPath("$.count").value(1));
    as(a, get("/v1/notifications"))
        .andExpect(jsonPath("$.total").value(0))
        .andExpect(jsonPath("$.data.length()").value(2));
  }
}
