package com.nextloop.ospital.golden;

import static org.assertj.core.api.Assertions.assertThat;

import com.nextloop.ospital.FakeFileStorage;
import com.nextloop.ospital.TestcontainersConfig;
import com.nextloop.ospital.platform.storage.FileStorage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Replays the PoC's recorded login, register and user calls (recordings 003 to 053) against the
 * Java routes with real logins. Differences that were decided on purpose are listed in {@link
 * #DECIDED}; anything else fails the test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, IdentityGoldenReplayTests.FakeFiles.class})
@TestPropertySource(properties = "golden.replay=identity")
class IdentityGoldenReplayTests {
  /** Recording id to the reason Java answers differently on purpose. */
  static final Map<String, String> DECIDED =
      Map.of(
          "029", "D5: unknown sortBy is a 400 with a message, not a 500",
          "036", "Q6: a hospital cannot read another hospital's user (PoC answered 200)",
          "048", "D5: deleting an unknown user is a 404, not a 500");

  @TestConfiguration
  static class FakeFiles {
    @Bean
    @Primary
    FileStorage fakeFiles() {
      return new FakeFileStorage();
    }
  }

  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired TransactionTemplate tx;

  @BeforeEach
  void seed() {
    LarishaFixture.seed(jdbc, tx);
  }

  @Test
  void identityBehavesLikeThePoc() throws Exception {
    // 001 and 010 call the dropped GET /v1, 002 needs the claims routes. In 004 (wrong password)
    // and 018 (short password) the recorder masked the bad password as the valid test password, so
    // the replay would send a good one; IdentityIntegrationTests covers both cases.
    Set<String> skipped = Set.of("001", "002", "010", "004", "018");
    List<String> differences =
        LarishaFixture.replay(mvc)
            .replayWhere(
                "identity",
                rec -> {
                  int id = Integer.parseInt(rec.get("id").asString());
                  return id >= 3 && id <= 53 && !skipped.contains(rec.get("id").asString());
                });
    List<String> unexpected =
        differences.stream()
            .filter(d -> DECIDED.keySet().stream().noneMatch(id -> d.startsWith(id + " ")))
            .toList();
    assertThat(unexpected).as(String.join("\n", unexpected)).isEmpty();
    // every decided difference must still happen, otherwise this list is stale
    for (String id : DECIDED.keySet()) {
      assertThat(differences).as("decided difference " + id).anyMatch(d -> d.startsWith(id + " "));
    }
  }
}
