package com.nextloop.ospital;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.yaml.snakeyaml.Yaml;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The routes the service really serves and the routes of contracts/openapi.yaml must be the same
 * list. Adding or removing a route without updating the contract (node
 * test/golden/tools/build-openapi.mjs and build-postman.mjs) fails here.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class ContractCoverageTests {
  @Autowired MockMvc mvc;

  @Test
  void theContractListsExactlyTheRoutesTheServiceServes() throws Exception {
    assertThat(contractRoutes())
        .as(
            "contract (left) against the running service (right); see docs/api/README.md to regenerate")
        .isEqualTo(liveRoutes());
  }

  @SuppressWarnings("unchecked")
  private static Set<String> contractRoutes() throws IOException {
    Map<String, Object> spec =
        new Yaml().load(Files.readString(Path.of("../contracts/openapi.yaml")));
    Set<String> routes = new TreeSet<>();
    ((Map<String, Map<String, Object>>) spec.get("paths"))
        .forEach(
            (path, methods) -> {
              if (path.startsWith("/actuator")) {
                return; // served by Spring Boot Actuator, not by a controller of ours
              }
              methods.keySet().stream()
                  .filter(m -> Set.of("get", "post", "patch", "put", "delete").contains(m))
                  .forEach(m -> routes.add(m.toUpperCase() + " " + normalise(path)));
            });
    return routes;
  }

  private Set<String> liveRoutes() throws Exception {
    String json = mvc.perform(get("/openapi.json")).andReturn().getResponse().getContentAsString();
    JsonNode paths = JsonMapper.builder().build().readTree(json).get("paths");
    Set<String> routes = new TreeSet<>();
    paths
        .properties()
        .forEach(
            e -> {
              if (e.getKey().startsWith("/actuator")) {
                return;
              }
              e.getValue()
                  .properties()
                  .forEach(m -> routes.add(m.getKey().toUpperCase() + " " + normalise(e.getKey())));
            });
    return routes;
  }

  /** {@code /v1/users/{id}} and {@code /v1/users/{userId}} are the same route. */
  private static String normalise(String path) {
    return path.replaceAll("\\{[^}]+}", "{}");
  }
}
