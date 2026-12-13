package com.nextloop.ospital.golden;

import static org.assertj.core.api.Assertions.assertThat;

import com.nextloop.ospital.TestcontainersConfig;
import com.nextloop.ospital.platform.storage.FileUrlProvider;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Replays the PoC's recorded login, register and user calls (recordings 003 to 053) against the
 * Java routes with real logins. The three PoC seed users are created first. Differences that were
 * decided on purpose are listed in {@link #DECIDED}; anything else fails the test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, IdentityGoldenReplayTests.FakeFiles.class})
@TestPropertySource(properties = "golden.replay=identity")
class IdentityGoldenReplayTests {
  static final String PASSWORD = "golden-pass1";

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
    FileUrlProvider fakeFiles() {
      return key -> "http://files.test/" + key;
    }
  }

  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired org.springframework.transaction.support.TransactionTemplate tx;

  @BeforeEach
  void seed() {
    tx.executeWithoutResult(status -> seedInTransaction());
  }

  /** One transaction: the hospital and its login point at each other (checked at commit). */
  void seedInTransaction() {
    jdbc.sql("delete from hospitals.hospital").update();
    jdbc.sql("delete from identity.app_user").update();
    String hash = new BCryptPasswordEncoder(10).encode(PASSWORD);
    UUID hospital = UUID.randomUUID();
    insertUser(
        UUID.randomUUID(), "superadmin@larisha.test", hash, "Super Admin", "SUPER_ADMIN", 30);
    insertUser(UUID.randomUUID(), "admin@larisha.test", hash, "Admin", "ADMIN", 20);
    jdbc.sql(
            "insert into hospitals.hospital (id, name, rate_list_file_names) values (?, 'Larisha Hospital', '{hospitals/sample.pdf}')")
        .param(hospital)
        .update();
    jdbc.sql(
            "insert into identity.app_user (id, email, password_hash, name, role, hospital_id, address, created_at, updated_at)"
                + " values (?, 'hospital@larisha.test', ?, 'Larisha Hospital', 'HOSPITAL', ?, '141, Uptown Hill, Santancruz MH', now() - interval '10 seconds', now())")
        .params(hospital, hash, hospital)
        .update();
  }

  private void insertUser(
      UUID id, String email, String hash, String name, String role, int ageSeconds) {
    jdbc.sql(
            "insert into identity.app_user (id, email, password_hash, name, role, created_at, updated_at)"
                + " values (?, ?, ?, ?, ?, now() - make_interval(secs => ?), now())")
        .params(id, email, hash, name, role, ageSeconds)
        .update();
  }

  @Test
  void identityBehavesLikeThePoc() throws Exception {
    GoldenReplay replay =
        new GoldenReplay(mvc, Map.of(), Map.of("{{TEST_PASSWORD}}", PASSWORD))
            .withRealLogins(
                Map.of(
                    "sa", "superadmin@larisha.test",
                    "admin", "admin@larisha.test",
                    "hospA", "hospital@larisha.test",
                    "hospB", "hospital-b@larisha.test",
                    "mgrA", "manager-a@larisha.test"),
                PASSWORD);
    // 001 and 010 call the dropped GET /v1, 002 needs the claims routes. In 004 (wrong password)
    // and 018 (short password) the recorder masked the bad password as the valid test password, so
    // the replay would send a good one; IdentityIntegrationTests covers both cases.
    Set<String> skipped = Set.of("001", "002", "010", "004", "018");
    List<String> differences =
        replay.replayWhere(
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
