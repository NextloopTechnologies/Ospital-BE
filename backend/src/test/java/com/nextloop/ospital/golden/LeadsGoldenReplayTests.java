package com.nextloop.ospital.golden;

import static org.assertj.core.api.Assertions.assertThat;

import com.nextloop.ospital.TestcontainersConfig;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Replays the recorded PoC leads traffic (recordings named "leads ...") against the Java routes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@TestPropertySource(properties = {"hms.leads.api-key=golden-key", "golden.replay=true"})
class LeadsGoldenReplayTests {
  @Autowired MockMvc mvc;

  @Test
  void leadsBehaveLikeThePoc() throws Exception {
    GoldenReplay replay =
        new GoldenReplay(
            mvc,
            Map.of(
                "admin", List.of("LEAD_LIST", "LEAD_UPDATE"),
                "hospA", List.of("CLAIM_LIST")),
            Map.of("{{LEADS_KEY}}", "golden-key"));
    List<String> differences = replay.replay("leads ");
    assertThat(differences).as(String.join("\n", differences)).isEmpty();
  }
}
