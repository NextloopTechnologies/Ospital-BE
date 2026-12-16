package com.nextloop.ospital.golden;

import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The state the PoC recordings start from (its seed: three users, the Larisha hospital and one
 * patient), and the replay settings that go with it. Shared by the golden replay tests.
 */
final class LarishaFixture {
  static final String PASSWORD = "golden-pass1";

  private LarishaFixture() {}

  /** Recorded caller to login email. */
  static final Map<String, String> LOGINS =
      Map.of(
          "sa", "superadmin@larisha.test",
          "admin", "admin@larisha.test",
          "hospA", "hospital@larisha.test",
          "hospB", "hospital-b@larisha.test",
          "mgrA", "manager-a@larisha.test");

  static GoldenReplay replay(MockMvc mvc) {
    return new GoldenReplay(mvc, Map.of(), Map.of("{{TEST_PASSWORD}}", PASSWORD))
        .withRealLogins(LOGINS, PASSWORD);
  }

  /** Empties the database and creates the seed, in one transaction. */
  static void seed(JdbcClient jdbc, TransactionTemplate tx) {
    tx.executeWithoutResult(status -> seedInTransaction(jdbc));
  }

  private static void seedInTransaction(JdbcClient jdbc) {
    jdbc.sql("delete from claims.document").update();
    jdbc.sql("delete from claims.query").update();
    jdbc.sql("delete from claims.enhancement").update();
    jdbc.sql("delete from claims.claim").update();
    jdbc.sql("delete from hospitals.patient").update();
    jdbc.sql("delete from hospitals.hospital").update();
    jdbc.sql("delete from identity.app_user").update();
    String hash = new BCryptPasswordEncoder(10).encode(PASSWORD);
    UUID hospital = UUID.randomUUID();
    user(
        jdbc, UUID.randomUUID(), "superadmin@larisha.test", hash, "Super Admin", "SUPER_ADMIN", 30);
    user(jdbc, UUID.randomUUID(), "admin@larisha.test", hash, "Admin", "ADMIN", 20);
    jdbc.sql(
            "insert into hospitals.hospital (id, name, hospital_name, rate_list_file_names) values (?, 'Larisha Hospital', 'Larisha Hospital', '{hospitals/sample.pdf}')")
        .param(hospital)
        .update();
    jdbc.sql(
            "insert into identity.app_user (id, email, password_hash, name, role, hospital_id, address, created_at, updated_at)"
                + " values (?, 'hospital@larisha.test', ?, 'Larisha Hospital', 'HOSPITAL', ?, '141, Uptown Hill, Santancruz MH', now() - interval '10 seconds', now())")
        .params(hospital, hash, hospital)
        .update();
    jdbc.sql(
            "insert into hospitals.patient (id, name, age, hospital_id, created_at) values (?, 'John Doe', 35, ?, now() - interval '5 seconds')")
        .params(UUID.randomUUID(), hospital)
        .update();
  }

  private static void user(
      JdbcClient jdbc,
      UUID id,
      String email,
      String hash,
      String name,
      String role,
      int ageSeconds) {
    jdbc.sql(
            "insert into identity.app_user (id, email, password_hash, name, role, created_at, updated_at)"
                + " values (?, ?, ?, ?, ?, now() - make_interval(secs => ?), now())")
        .params(id, email, hash, name, role, ageSeconds)
        .update();
  }
}
