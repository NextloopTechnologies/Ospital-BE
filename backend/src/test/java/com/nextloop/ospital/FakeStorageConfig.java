package com.nextloop.ospital;

import com.nextloop.ospital.platform.storage.FileStorage;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Replaces the storage provider with an in-memory one that tests can inspect. */
@TestConfiguration(proxyBeanMethods = false)
public class FakeStorageConfig {
  public static final FakeFileStorage STORAGE = new FakeFileStorage();

  @Bean
  @Primary
  FileStorage fakeStorage() {
    return STORAGE;
  }
}
