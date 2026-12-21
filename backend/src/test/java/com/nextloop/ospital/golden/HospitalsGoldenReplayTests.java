package com.nextloop.ospital.golden;

import static org.assertj.core.api.Assertions.assertThat;

import com.nextloop.ospital.TestcontainersConfig;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Replays the PoC's recorded patient calls (070 to 091, 220 and 221). The calls that create
 * hospital B and manager A (logins and user creates) run first because the patient calls use them.
 * The delete-with-claims calls (223 to 228) need the claims routes and are replayed with them.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@TestPropertySource(properties = "golden.replay=hospitals")
class HospitalsGoldenReplayTests {
  /** Logins and user creates the patient recordings depend on. */
  static final Set<String> SETUP = Set.of("007", "008", "009", "011", "012", "021", "022");

  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired TransactionTemplate tx;

  @BeforeEach
  void seed() {
    LarishaFixture.seed(jdbc, tx);
  }

  @Test
  void patientsBehaveLikeThePoc() throws Exception {
    List<String> differences =
        LarishaFixture.replay(mvc)
            .replayWhere(
                "patients",
                rec -> {
                  String id = rec.get("id").asString();
                  int n = Integer.parseInt(id);
                  return SETUP.contains(id) || (n >= 70 && n <= 91) || n == 220 || n == 221;
                });
    assertThat(differences).as(String.join("\n", differences)).isEmpty();
  }
}
