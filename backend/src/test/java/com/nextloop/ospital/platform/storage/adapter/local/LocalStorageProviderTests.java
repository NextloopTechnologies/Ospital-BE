package com.nextloop.ospital.platform.storage.adapter.local;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nextloop.ospital.platform.storage.FileStorage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalStorageProviderTests {
  @TempDir Path dir;

  private FileStorage storage() {
    return new LocalStorageProvider(new LocalProperties(dir.toString())).create();
  }

  @Test
  void storesFilesWithMetadataAndDeletesThem() throws Exception {
    FileStorage storage = storage();
    storage.put(
        "claims/a_1.pdf", "hello".getBytes(), "application/pdf", Map.of("owner-scope", "h1"));
    assertThat(Files.readString(dir.resolve("claims/a_1.pdf"))).isEqualTo("hello");
    assertThat(storage.metadata("claims/a_1.pdf"))
        .hasValueSatisfying(
            m ->
                assertThat(m)
                    .containsEntry("owner-scope", "h1")
                    .containsEntry("content-type", "application/pdf"));
    assertThat(storage.downloadUrl("claims/a_1.pdf")).isNull();
    storage.delete(List.of("claims/a_1.pdf"));
    assertThat(storage.metadata("claims/a_1.pdf")).isEmpty();
  }

  @Test
  void aKeyCanNeverLeaveTheStorageFolder() {
    assertThatThrownBy(() -> storage().put("../escape.txt", new byte[1], "text/plain", Map.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
