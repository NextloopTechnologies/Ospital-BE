package com.nextloop.ospital.platform.system;

import java.time.Instant;
import java.time.OffsetDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public and unauthenticated, so it must stay a cheap read: no writes, no table scans. */
@Service
public class SystemInfoService {
  private final JdbcClient jdbc;
  private final String name;
  private final String version;

  SystemInfoService(
      JdbcClient jdbc,
      @Value("${spring.application.name}") String name,
      @Value("${hms.version:dev}") String version) {
    this.jdbc = jdbc;
    this.name = name;
    this.version = version;
  }

  @Transactional(readOnly = true)
  public SystemInfo describe() {
    Instant dbTime = jdbc.sql("select now()").query(OffsetDateTime.class).single().toInstant();
    return new SystemInfo(name, version, dbTime);
  }
}
