package com.nextloop.ospital;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class SystemInfoIntegrationTests {
  @Autowired MockMvc mvc;

  @Test
  void infoIsPublicAndTalksToTheDatabase() throws Exception {
    mvc.perform(get("/v1/system/info"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("ospital-api"));
  }

  @Test
  void otherRoutesNeedAuthenticationAndUseThePocErrorBody() throws Exception {
    mvc.perform(get("/v1/claims"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("No auth token"))
        .andExpect(jsonPath("$.error").value("Unauthorized"))
        .andExpect(jsonPath("$.statusCode").value(401));
  }

  @Test
  void healthIsPublic() throws Exception {
    mvc.perform(get("/actuator/health")).andExpect(status().isOk());
  }

  @Test
  void requestIdIsEchoedOrCreated() throws Exception {
    mvc.perform(get("/actuator/health").header("X-Request-Id", "abc-123"))
        .andExpect(header().string("X-Request-Id", "abc-123"));
    mvc.perform(get("/actuator/health")).andExpect(header().exists("X-Request-Id"));
  }

  @Test
  void swaggerPagesAndTheirConfigAreReachable() throws Exception {
    mvc.perform(get("/openapi.json")).andExpect(status().isOk());
    mvc.perform(get("/openapi.json/swagger-config"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.url").value("/openapi.json"));
    mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
  }
}
