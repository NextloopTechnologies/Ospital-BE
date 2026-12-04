package com.nextloop.ospital;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nextloop.ospital.leads.LeadReceived;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Behaviour copied from golden recordings 229-241 of the NestJS PoC. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@TestPropertySource(properties = "hms.leads.api-key=test-key")
@RecordApplicationEvents
class LeadsIntegrationTests {
  static final String LEAD =
      """
      {"name":"Dr. Rao","hospital":"City Care","phone":"+91 98765 43210",
       "email":"rao@example.test","city":"Pune","volume":"25 - 100","message":"Interested in a demo"}
      """;

  @Autowired MockMvc mvc;
  @Autowired ApplicationEvents events;

  private String create(String json) throws Exception {
    MvcResult r =
        mvc.perform(
                post("/v1/leads")
                    .header("x-leads-key", "test-key")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json))
            .andExpect(status().isCreated())
            .andReturn();
    return com.jayway.jsonpath.JsonPath.read(r.getResponse().getContentAsString(), "$.id");
  }

  @Test
  void createStoresTrimsAndPublishesEvent() throws Exception {
    String id =
        create(
            "{\"name\":\"  Ann  \",\"hospital\":\" Metro \",\"phone\":\"9876543210\",\"email\":\"\"}");
    assertThat(events.stream(LeadReceived.class)).anyMatch(e -> e.leadId().toString().equals(id));
    mvc.perform(
            get("/v1/leads")
                .with(user("a").authorities(() -> "LEAD_LIST"))
                .param("search", "metro"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total").value(1))
        .andExpect(jsonPath("$.data[0].name").value("Ann"))
        .andExpect(jsonPath("$.data[0].email").value((Object) null))
        .andExpect(jsonPath("$.data[0].source").value("website"))
        .andExpect(jsonPath("$.data[0].status").value("NEW"))
        .andExpect(
            jsonPath("$.data[0].createdAt")
                .value(
                    org.hamcrest.Matchers.matchesPattern(
                        "\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d\\.\\d{3}Z")));
  }

  @Test
  void wrongOrMissingKeyIs401() throws Exception {
    mvc.perform(
            post("/v1/leads")
                .header("x-leads-key", "nope")
                .contentType(MediaType.APPLICATION_JSON)
                .content(LEAD))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Invalid leads key"))
        .andExpect(jsonPath("$.error").value("Unauthorized"));
    mvc.perform(post("/v1/leads").contentType(MediaType.APPLICATION_JSON).content(LEAD))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void invalidPhoneAndUnknownFieldGive400WithMessageList() throws Exception {
    mvc.perform(
            post("/v1/leads")
                .header("x-leads-key", "test-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Dr. Rao\",\"hospital\":\"City Care\",\"phone\":\"abc\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("phone must be a valid phone number"))
        .andExpect(jsonPath("$.error").value("Bad Request"))
        .andExpect(jsonPath("$.statusCode").value(400));
    mvc.perform(
            post("/v1/leads")
                .header("x-leads-key", "test-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"name\":\"Dr. Rao\",\"hospital\":\"City Care\",\"phone\":\"9876543210\",\"extra\":1}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("property extra should not exist"));
  }

  @Test
  void listNeedsPermissionAndValidatesQuery() throws Exception {
    mvc.perform(get("/v1/leads").with(user("h").authorities(() -> "CLAIM_LIST")))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message").value("Access denied: insufficient permission"));
    mvc.perform(
            get("/v1/leads")
                .with(user("a").authorities(() -> "LEAD_LIST"))
                .param("sortBy", "phone"))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]")
                .value(
                    "sortBy must be one of the following values: createdAt, updatedAt, name, hospital, status"));
    mvc.perform(get("/v1/leads").with(user("a").authorities(() -> "LEAD_LIST")).param("take", "51"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("take must not be greater than 50"));
  }

  @Test
  void pagingFollowsThePocRules() throws Exception {
    for (String n : new String[] {"Aa", "Bb", "Cc", "Dd"}) {
      create(
          "{\"name\":\"" + n + "x\",\"hospital\":\"PagingTestHospital\",\"phone\":\"9876543210\"}");
    }
    var admin = user("a").authorities(() -> "LEAD_LIST");
    mvc.perform(
            get("/v1/leads")
                .with(admin)
                .param("search", "PagingTest")
                .param("sortBy", "name")
                .param("sortOrder", "asc")
                .param("take", "2")
                .param("skip", "1"))
        .andExpect(jsonPath("$.total").value(4))
        .andExpect(jsonPath("$.data[0].name").value("Bbx"))
        .andExpect(jsonPath("$.data[1].name").value("Ccx"));
    mvc.perform(
            get("/v1/leads")
                .with(admin)
                .param("search", "PagingTest")
                .param("sortBy", "name")
                .param("sortOrder", "asc")
                .param("take", "-2"))
        .andExpect(jsonPath("$.data[0].name").value("Ccx"))
        .andExpect(jsonPath("$.data[1].name").value("Ddx"));
    mvc.perform(
            get("/v1/leads")
                .with(admin)
                .param("search", "PagingTest")
                .param("sortBy", "name")
                .param("sortOrder", "asc")
                .param("take", "-2")
                .param("skip", "1"))
        .andExpect(jsonPath("$.data[0].name").value("Bbx"))
        .andExpect(jsonPath("$.data[1].name").value("Ccx"));
    mvc.perform(get("/v1/leads").with(admin).param("search", "PagingTest").param("take", "0"))
        .andExpect(jsonPath("$.total").value(4))
        .andExpect(jsonPath("$.data.length()").value(0));
  }

  @Test
  void updateStatusAndErrors() throws Exception {
    String id = create(LEAD);
    var updater = user("a").authorities(() -> "LEAD_UPDATE");
    mvc.perform(
            patch("/v1/leads/" + id)
                .with(updater)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"CONTACTED\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CONTACTED"));
    mvc.perform(
            patch("/v1/leads/" + id)
                .with(updater)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"LOST\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]")
                .value(
                    "status must be one of the following values: NEW, CONTACTED, CONVERTED, CLOSED"));
    mvc.perform(
            patch("/v1/leads/abc")
                .with(updater)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"CLOSED\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Validation failed (uuid is expected)"));
    mvc.perform(
            patch("/v1/leads/00000000-0000-4000-8000-000000000000")
                .with(updater)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"CLOSED\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Record not found"))
        .andExpect(jsonPath("$.error").value("NotFoundError"))
        .andExpect(jsonPath("$.path").value("/v1/leads/00000000-0000-4000-8000-000000000000"));
  }
}
