package com.nextloop.ospital.claims.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

/** The dashboard's small formulas match the PoC's JavaScript. */
class DashboardMathTests {
  @Test
  void percentIsTwoDecimalsAndZeroWhenThereAreNoClaims() {
    assertThat(DashboardService.percent(0, 0)).isEqualTo("0.00");
    assertThat(DashboardService.percent(3, 1)).isEqualTo("33.33");
    assertThat(DashboardService.percent(3, 2)).isEqualTo("66.67");
    assertThat(DashboardService.percent(8, 1)).isEqualTo("12.50");
    assertThat(DashboardService.percent(5, 2)).isEqualTo("40.00");
  }

  @Test
  void monthsBeforeRollsOverLikeJavaScriptSetMonth() {
    Instant march31 = Instant.parse("2026-03-31T10:00:00Z");
    assertThat(DashboardService.monthsBefore(march31, 1))
        .isEqualTo(Instant.parse("2026-03-03T10:00:00Z"));
    assertThat(DashboardService.monthsBefore(Instant.parse("2030-12-31T00:00:00Z"), 3))
        .isEqualTo(Instant.parse("2030-10-01T00:00:00Z"));
    assertThat(DashboardService.monthsBefore(Instant.parse("2026-02-15T00:00:00Z"), 12))
        .isEqualTo(Instant.parse("2025-02-15T00:00:00Z"));
  }

  @Test
  void datesAreReadLikeNewDate() {
    assertThat(DashboardService.parseDate("2026-01-01"))
        .isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
    assertThat(DashboardService.parseDate("2026-01-01T10:00:00Z"))
        .isEqualTo(Instant.parse("2026-01-01T10:00:00Z"));
    assertThat(DashboardService.parseDate("2026-01-01T10:00:00+05:30"))
        .isEqualTo(Instant.parse("2026-01-01T04:30:00Z"));
    assertThat(DashboardService.parseDate("2026-01-01T10:00:00"))
        .isEqualTo(Instant.parse("2026-01-01T10:00:00Z"));
    assertThat(DashboardService.parseDate("x")).isNull();
    assertThat(DashboardService.parseDate("")).isNull();
    assertThat(DashboardService.parseDate(null)).isNull();
  }
}
