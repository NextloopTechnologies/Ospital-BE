package com.nextloop.ospital.files.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** File names follow the PoC (Node's path.extname and the sanitising rules). */
class FileNamingTests {
  @Test
  void extensionIsFromTheLastDotOfTheFileName() {
    assertThat(FileService.extension("a.tar.gz")).isEqualTo(".gz");
    assertThat(FileService.extension("report.XLSX")).isEqualTo(".XLSX");
    assertThat(FileService.extension(".hidden")).isEmpty();
    assertThat(FileService.extension("noext")).isEmpty();
    assertThat(FileService.extension("dir.v2/noext")).isEmpty();
  }

  @Test
  void safeNameDropsTheExtensionReplacesOddCharactersAndCutsAtFifty() {
    assertThat(FileService.safeName("Scan One.png", ".png")).isEqualTo("Scan_One");
    assertThat(FileService.safeName("naïve (1).pdf", ".pdf")).isEqualTo("na_ve__1_");
    assertThat(FileService.safeName("x".repeat(80) + ".pdf", ".pdf")).hasSize(50);
    assertThat(FileService.safeName("noext", "")).isEqualTo("noext");
  }
}
