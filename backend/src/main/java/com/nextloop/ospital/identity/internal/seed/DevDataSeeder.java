package com.nextloop.ospital.identity.internal.seed;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the three PoC test users (super admin, admin, one hospital) on an empty database. Runs
 * only with the {@code local} or {@code dev} profile, never on prod, and does nothing when any user
 * exists (same rule as the PoC seed). Real data arrives through the import tool, not this class.
 */
@Component
@Profile({"local", "dev"})
class DevDataSeeder implements ApplicationRunner {
  private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

  private final JdbcClient jdbc;
  private final SeedProperties seed;
  private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(10);

  DevDataSeeder(JdbcClient jdbc, SeedProperties seed) {
    this.jdbc = jdbc;
    this.seed = seed;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (isBlank(seed.superAdminEmail()) || isBlank(seed.superAdminPassword())) {
      log.info("Seed skipped: HMS_SEED_* values are not set");
      return;
    }
    long users = jdbc.sql("select count(*) from identity.app_user").query(Long.class).single();
    if (users > 0) {
      log.info("Seed skipped: users already exist");
      return;
    }
    insertUser(
        UUID.randomUUID(),
        seed.superAdminEmail(),
        seed.superAdminPassword(),
        "Super Admin",
        "SUPER_ADMIN");
    if (!isBlank(seed.adminEmail())) {
      insertUser(UUID.randomUUID(), seed.adminEmail(), seed.adminPassword(), "Admin", "ADMIN");
    }
    if (!isBlank(seed.hospitalEmail())) {
      UUID hospitalId = UUID.randomUUID();
      String name = isBlank(seed.hospitalName()) ? "Test Hospital" : seed.hospitalName();
      jdbc.sql("insert into hospitals.hospital (id, name) values (?, ?)")
          .params(hospitalId, name)
          .update();
      // hospitals.hospital.id equals the hospital login's user id (see V3)
      insertUser(hospitalId, seed.hospitalEmail(), seed.hospitalPassword(), name, "HOSPITAL");
    }
    log.info("Seeded local test users");
  }

  private void insertUser(UUID id, String email, String password, String name, String role) {
    jdbc.sql(
            "insert into identity.app_user (id, email, password_hash, name, role)"
                + " values (?, ?, ?, ?, ?)")
        .params(id, email.toLowerCase(), encoder.encode(password), name, role)
        .update();
  }

  private static boolean isBlank(String v) {
    return v == null || v.isBlank();
  }
}
