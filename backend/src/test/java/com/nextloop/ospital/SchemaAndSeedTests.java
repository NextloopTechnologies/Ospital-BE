package com.nextloop.ospital;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/** An empty database becomes a working environment from the migrations and the seed alone. */
@SpringBootTest
@Import(TestcontainersConfig.class)
@ActiveProfiles("local")
@TestPropertySource(
    properties = {
      "hms.seed.super-admin-email=Root@Example.test",
      "hms.seed.super-admin-password=pw-super",
      "hms.seed.admin-email=seed-admin@example.test",
      "hms.seed.admin-password=pw-admin",
      "hms.seed.hospital-email=seed-hosp@example.test",
      "hms.seed.hospital-password=pw-hosp",
      "hms.seed.hospital-name=Seed Hospital"
    })
class SchemaAndSeedTests {
  @Autowired JdbcClient jdbc;

  @Test
  void everyModuleOwnsItsSchemaAndTables() {
    List<String> tables =
        jdbc.sql(
                "select table_schema || '.' || table_name from information_schema.tables"
                    + " where table_schema in ('identity','hospitals','claims','comms','audit','leads')")
            .query(String.class)
            .list();
    assertThat(tables)
        .contains(
            "identity.app_user",
            "hospitals.hospital",
            "hospitals.patient",
            "claims.claim",
            "claims.enhancement",
            "claims.query",
            "claims.document",
            "comms.comment",
            "comms.notification",
            "audit.activity_log",
            "leads.lead");
  }

  @Test
  void seedCreatesThreeUsersWithHashedPasswordsAndOneHospital() {
    assertThat(
            jdbc.sql("select role from identity.app_user order by role").query(String.class).list())
        .containsExactlyInAnyOrder("SUPER_ADMIN", "ADMIN", "HOSPITAL");
    String email =
        jdbc.sql("select email from identity.app_user where role = 'SUPER_ADMIN'")
            .query(String.class)
            .single();
    assertThat(email).isEqualTo("root@example.test");
    String hash =
        jdbc.sql("select password_hash from identity.app_user where role = 'ADMIN'")
            .query(String.class)
            .single();
    assertThat(new BCryptPasswordEncoder().matches("pw-admin", hash)).isTrue();
    assertThat(
            jdbc.sql(
                    "select count(*) from hospitals.hospital h join identity.app_user u on u.id = h.id"
                        + " where u.role = 'HOSPITAL'")
                .query(Long.class)
                .single())
        .isEqualTo(1);
  }

  @Test
  void databaseRejectsValuesTheApiWouldNeverAccept() {
    assertThatThrownBy(
            () ->
                jdbc.sql(
                        "insert into claims.document (id, file_name, type) values (?, 'a', 'NOT_A_TYPE')")
                    .param(UUID.randomUUID())
                    .update())
        .hasMessageContaining("document_type_check");
    assertThatThrownBy(
            () ->
                jdbc.sql(
                        "insert into identity.app_user (id, email, password_hash, name, role)"
                            + " values (?, 'root@example.test', 'x', 'dup', 'ADMIN')")
                    .param(UUID.randomUUID())
                    .update())
        .hasMessageContaining("app_user_email_key");
  }

  @Autowired javax.sql.DataSource dataSource;

  /** The documented sample data fits the schema (rolled back, so other tests are unaffected). */
  @Test
  @org.springframework.transaction.annotation.Transactional
  void sampleDataLoadsIntoTheSchema() {
    org.springframework.jdbc.datasource.init.ScriptUtils.executeSqlScript(
        org.springframework.jdbc.datasource.DataSourceUtils.getConnection(dataSource),
        new org.springframework.core.io.FileSystemResource(
            "../tools/data-import/sample/java-sample-data.sql"));
    assertThat(jdbc.sql("select count(*) from claims.claim").query(Long.class).single())
        .isEqualTo(2);
    assertThat(
            jdbc.sql("select hospital_id from claims.claim where ref_number = 'CLM-00001'")
                .query(UUID.class)
                .single())
        .isEqualTo(UUID.fromString("33333333-3333-4333-8333-333333333333"));
  }

  @Test
  void systemEventTableIsGone() {
    assertThat(
            jdbc.sql(
                    "select count(*) from information_schema.tables where table_name = 'system_event'")
                .query(Long.class)
                .single())
        .isZero();
  }
}
