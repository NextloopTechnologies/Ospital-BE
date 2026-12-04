package com.nextloop.ospital.platform.system;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SystemInfoService {
  private final SystemEventRepository events;
  private final JdbcClient jdbc;
  private final String name;
  private final String version;

  SystemInfoService(
      SystemEventRepository events,
      JdbcClient jdbc,
      @Value("${spring.application.name}") String name,
      @Value("${hms.version:dev}") String version) {
    this.events = events;
    this.jdbc = jdbc;
    this.name = name;
    this.version = version;
  }

  @Transactional
  public SystemInfo describe() {
    events.save(new SystemEvent(UUID.randomUUID(), "info-requested", Instant.now()));
    Instant dbTime = jdbc.sql("select now()").query(OffsetDateTime.class).single().toInstant();
    return new SystemInfo(name, version, dbTime, events.count());
  }
}
