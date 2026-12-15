package com.nextloop.ospital.golden;

import static org.assertj.core.api.Assertions.assertThat;

import com.nextloop.ospital.FakeStorageConfig;
import com.nextloop.ospital.TestcontainersConfig;
import java.util.List;
import java.util.Map;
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
 * Replays the PoC's recorded claim calls (092 to 157, 198 to 219, 224, 225) together with what they
 * depend on: the logins and user creates, the uploads (054 to 064, 066 to 069), the patient calls
 * and the patient deletes that need claims (223, 226 to 228). Differences decided on purpose are
 * listed in {@link #DECIDED}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, FakeStorageConfig.class})
@TestPropertySource(properties = "golden.replay=claims")
class ClaimsGoldenReplayTests {
  static final Set<String> SETUP =
      Set.of("007", "008", "009", "011", "012", "021", "022", "040", "042");

  /**
   * Recordings 100 and 130 send a date alone, which the PoC answers with a 500 and Java accepts
   * (D16). Replaying them would add a claim the PoC never had and shift every later list, so they
   * are covered by ClaimIntegrationTests instead.
   */
  static final Set<String> SKIPPED = Set.of("100", "130");

  private static final String ORPHAN_NEWS =
      "D2: the PoC wrote notifications and chat lines for claims and enhancements whose creation then"
          + " failed (097, 140); Java rolls everything back, so counts are lower. Messages are equal";

  /** Recording id to the reason Java answers differently on purpose. */
  static final Map<String, String> DECIDED = new java.util.LinkedHashMap<>();

  static {
    DECIDED.put("115", "D5: an unknown sortBy is a 400 with a message, not a 500");
    DECIDED.put("142", "D15: an enhancement on an unassigned claim works; the PoC answered 500");
    DECIDED.put(
        "156",
        "detail: the PoC kept an empty enhancement from a failed create (D2) and listed rows in"
            + " storage order; Java lists documents and enhancements by time. Fields are equal");
    DECIDED.put("157", "Q10: deleting a draft that has enhancements is a 409, not a 500");
    for (String id : new String[] {"188", "189", "190", "196", "197"}) {
      DECIDED.put(id, ORPHAN_NEWS);
    }
    DECIDED.put("215", "Q15: bulk delete answers {deletedFiles: [keys]}, not the raw AWS result");
    DECIDED.put("216", "Q15: bulk delete answers {deletedFiles: [keys]}, not the raw AWS result");
    DECIDED.put("228", "another hospital's patient is a 404, not a hint that it has claims");
  }

  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired TransactionTemplate tx;

  @BeforeEach
  void seed() {
    jdbc.sql("delete from claims.document").update();
    jdbc.sql("delete from claims.query").update();
    jdbc.sql("delete from claims.enhancement").update();
    jdbc.sql("delete from claims.claim").update();
    jdbc.sql("alter sequence claims.claim_ref_seq restart with 1").update();
    LarishaFixture.seed(jdbc, tx);
  }

  /**
   * Recording 097 fails with "Failed to create documents!" but the PoC had already saved the claim
   * (defect D2). Java creates nothing in that case (Q2). The later lists contain that orphan, so
   * the replay adds the same row to keep them comparable.
   */
  private void pocLeftoverOf(String recordingId) {
    if (!recordingId.equals("097")) {
      return;
    }
    jdbc.sql(
            "insert into claims.claim (id, ref_number, patient_id, hospital_id, doctor_name, insurance_company, tpa_name, status)"
                + " select gen_random_uuid(), 'CLM-' || lpad(nextval('claims.claim_ref_seq')::text, 5, '0'), p.id, p.hospital_id,"
                + " 'Dr. Mehta', 'Star Health', 'Medi Assist', 'PENDING' from hospitals.patient p where p.name = 'Ravi Kumar'")
        .update();
  }

  @Test
  void claimsBehaveLikeThePoc() throws Exception {
    List<String> differences =
        LarishaFixture.replay(mvc)
            .afterEach(this::pocLeftoverOf)
            .replayWhere(
                "claims",
                rec -> {
                  String id = rec.get("id").asString();
                  int n = Integer.parseInt(id);
                  boolean upload = n >= 54 && n <= 69 && n != 65;
                  if (SKIPPED.contains(id)) {
                    return false;
                  }
                  return SETUP.contains(id)
                      || upload
                      || (n >= 70 && n <= 197)
                      || (n >= 198 && n <= 216)
                      || (n >= 217 && n <= 219)
                      || (n >= 220 && n <= 228);
                });
    List<String> unexpected =
        differences.stream()
            .filter(d -> DECIDED.keySet().stream().noneMatch(id -> d.startsWith(id + " ")))
            .toList();
    assertThat(unexpected).as(String.join("\n", unexpected)).isEmpty();
    for (String id : DECIDED.keySet()) {
      assertThat(differences).as("decided difference " + id).anyMatch(d -> d.startsWith(id + " "));
    }
  }
}
