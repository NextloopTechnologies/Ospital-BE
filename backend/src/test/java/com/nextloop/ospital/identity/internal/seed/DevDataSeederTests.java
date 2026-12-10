package com.nextloop.ospital.identity.internal.seed;

import static org.assertj.core.api.Assertions.assertThat;

import com.nextloop.ospital.TestcontainersConfig;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** Runs the seeder by hand on an emptied database; every test is rolled back. */
@SpringBootTest
@Import(TestcontainersConfig.class)
@ActiveProfiles("local")
@Transactional
class DevDataSeederTests {
  @Autowired JdbcClient jdbc;

  @BeforeEach
  void emptyUsers() {
    jdbc.sql("delete from hospitals.hospital").update();
    jdbc.sql("delete from identity.app_user").update();
  }

  private List<String> emails() {
    return jdbc.sql("select email from identity.app_user order by email")
        .query(String.class)
        .list();
  }

  @Test
  void emailWithoutPasswordSkipsThatUserInsteadOfCrashing() {
    var props =
        new SeedProperties(
            "root@example.test", "pw", "admin@example.test", "", "h@example.test", null, null);
    new DevDataSeeder(jdbc, props).run(null);
    assertThat(emails()).containsExactly("root@example.test");
  }

  @Test
  void emailsAreLowerCasedWithoutLocaleSurprises() {
    java.util.Locale previous = java.util.Locale.getDefault();
    java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr-TR"));
    try {
      new DevDataSeeder(
              jdbc, new SeedProperties("ROOT@EXAMPLE.TEST", "pw", null, null, null, null, null))
          .run(null);
    } finally {
      java.util.Locale.setDefault(previous);
    }
    assertThat(emails()).containsExactly("root@example.test");
  }

  @Test
  void seedingTwiceDoesNothing() {
    var props = new SeedProperties("root@example.test", "pw", null, null, null, null, null);
    new DevDataSeeder(jdbc, props).run(null);
    new DevDataSeeder(jdbc, props).run(null);
    assertThat(emails()).hasSize(1);
  }
}
