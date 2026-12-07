package com.nextloop.ospital;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * What a client can get wrong, not what it should get right. Every new route gets the same checks
 * (see docs/standards.md, "Negative-case checklist").
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@TestPropertySource(
    properties = {
      "hms.leads.api-key=test-key",
      "spring.jpa.properties.hibernate.generate_statistics=true"
    })
class NegativeCaseTests {
  static final String VALID =
      "{\"name\":\"Dr. Rao\",\"hospital\":\"City Care\",\"phone\":\"+91 98765 43210\"}";

  @Autowired MockMvc mvc;
  @Autowired EntityManagerFactory emf;

  @Test
  void wrongMethodIs405NotAServerError() throws Exception {
    mvc.perform(post("/v1/system/info"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(jsonPath("$.statusCode").value(405));
  }

  @Test
  void wrongContentTypeIs415() throws Exception {
    mvc.perform(
            post("/v1/leads")
                .header("x-leads-key", "test-key")
                .contentType(MediaType.TEXT_PLAIN)
                .content(VALID))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.statusCode").value(415));
  }

  @Test
  void malformedJsonIs400() throws Exception {
    mvc.perform(
            post("/v1/leads")
                .header("x-leads-key", "test-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{not json"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void numberWhereTextIsExpectedIsRejected() throws Exception {
    mvc.perform(
            post("/v1/leads")
                .header("x-leads-key", "test-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":123,\"hospital\":\"City Care\",\"phone\":\"+91 98765 43210\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("name must be a string"));
  }

  @Test
  void unknownRouteIs404EvenWithoutLogin() throws Exception {
    mvc.perform(get("/v1/nope")).andExpect(status().isNotFound());
  }

  @Test
  void knownRouteStillNeedsLogin() throws Exception {
    mvc.perform(get("/v1/leads")).andExpect(status().isUnauthorized());
  }

  @Test
  void searchTreatsPercentAndUnderscoreAsPlainText() throws Exception {
    mvc.perform(
            post("/v1/leads")
                .header("x-leads-key", "test-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID))
        .andExpect(status().isCreated());
    for (String wildcard : new String[] {"%", "_", "\\"}) {
      mvc.perform(
              get("/v1/leads")
                  .param("search", wildcard)
                  .with(user("a").authorities(() -> "LEAD_LIST")))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.total").value(0));
    }
  }

  @Test
  void systemInfoDoesNotWrite() throws Exception {
    Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
    stats.clear();
    mvc.perform(get("/v1/system/info"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.startupEvents").doesNotExist());
    assertThat(stats.getEntityInsertCount()).isZero();
  }

  @Test
  void creatingALeadIsOneStatement() throws Exception {
    Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
    stats.clear();
    mvc.perform(
            post("/v1/leads")
                .header("x-leads-key", "test-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID))
        .andExpect(status().isCreated());
    assertThat(stats.getEntityLoadCount()).as("no SELECT before INSERT").isZero();
    assertThat(stats.getEntityInsertCount()).isEqualTo(1);
  }

  @Test
  void keyIsCheckedBeforeTheBodyIsValidated() throws Exception {
    String invalid = "{\"name\":\"x\"}";
    mvc.perform(post("/v1/leads").contentType(MediaType.APPLICATION_JSON).content(invalid))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            post("/v1/leads")
                .header("x-leads-key", "wrong")
                .contentType(MediaType.APPLICATION_JSON)
                .content(invalid))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            post("/v1/leads")
                .header("x-leads-key", "test-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content(invalid))
        .andExpect(status().isBadRequest());
  }

  @Test
  void pagesOfEqualSortValuesNeitherRepeatNorSkipRows() throws Exception {
    for (int i = 0; i < 5; i++) {
      mvc.perform(
              post("/v1/leads")
                  .header("x-leads-key", "test-key")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      "{\"name\":\"Tie Break\",\"hospital\":\"Same Hospital\","
                          + "\"phone\":\"+91 98765 4321"
                          + i
                          + "\"}"))
          .andExpect(status().isCreated());
    }
    java.util.Set<String> ids = new java.util.HashSet<>();
    for (int skip = 0; skip < 6; skip += 2) {
      String json =
          mvc.perform(
                  get("/v1/leads")
                      .param("search", "same hospital")
                      .param("sortBy", "status")
                      .param("skip", String.valueOf(skip))
                      .param("take", "2")
                      .with(user("a").authorities(() -> "LEAD_LIST")))
              .andReturn()
              .getResponse()
              .getContentAsString();
      ids.addAll(com.jayway.jsonpath.JsonPath.<java.util.List<String>>read(json, "$.data[*].id"));
    }
    assertThat(ids).hasSize(5);
  }
}
