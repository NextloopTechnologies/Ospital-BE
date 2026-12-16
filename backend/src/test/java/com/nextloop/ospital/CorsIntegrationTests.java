package com.nextloop.ospital;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** CORS allow-list from HMS_CORS_ALLOWED_ORIGINS (the PoC's ALLOWED_ORIGINS rule). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@TestPropertySource(
    properties = "hms.cors.allowed-origins= https://app.example.test , http://localhost:3000/ ")
class CorsIntegrationTests {
  @Autowired MockMvc mvc;

  @Test
  void anAllowedOriginGetsTheHeadersAndVaryOrigin() throws Exception {
    mvc.perform(get("/actuator/health").header("Origin", "https://app.example.test"))
        .andExpect(status().isOk())
        .andExpect(header().string("Access-Control-Allow-Origin", "https://app.example.test"))
        .andExpect(header().string("Vary", org.hamcrest.Matchers.containsString("Origin")));
    // a trailing slash in the setting does not matter
    mvc.perform(get("/actuator/health").header("Origin", "http://localhost:3000"))
        .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
  }

  @Test
  void aPreflightFromAnAllowedOriginIsAnsweredWithoutLogin() throws Exception {
    mvc.perform(
            options("/v1/claims")
                .header("Origin", "https://app.example.test")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "authorization,content-type"))
        .andExpect(status().isNoContent())
        .andExpect(header().string("Access-Control-Allow-Origin", "https://app.example.test"))
        .andExpect(
            header().string("Access-Control-Allow-Methods", "GET,HEAD,PUT,PATCH,POST,DELETE"))
        .andExpect(header().string("Access-Control-Allow-Headers", "authorization,content-type"));
  }

  @Test
  void anOtherOriginIsRefusedWithThePocStyleBody() throws Exception {
    mvc.perform(get("/actuator/health").header("Origin", "https://evil.example.test"))
        .andExpect(status().isForbidden())
        .andExpect(
            jsonPath("$.message").value("Origin https://evil.example.test not allowed by CORS"))
        .andExpect(jsonPath("$.error").value("Forbidden"))
        .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    mvc.perform(
            options("/v1/claims")
                .header("Origin", "https://evil.example.test")
                .header("Access-Control-Request-Method", "POST"))
        .andExpect(status().isForbidden());
  }

  @Test
  void requestsWithoutAnOriginAndThePageOfTheServiceItselfAreFine() throws Exception {
    mvc.perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    // MockMvc requests are made to http://localhost: the service's own address
    mvc.perform(get("/actuator/health").header("Origin", "http://localhost"))
        .andExpect(status().isOk());
  }
}
